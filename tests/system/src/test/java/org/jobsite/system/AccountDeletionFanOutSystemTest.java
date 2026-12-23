package org.jobsite.system;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.awaitility.Awaitility;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.documentlanguage.contracts.api.DocumentPurpose;
import org.jobsite.documentlanguage.contracts.api.OwnerType;
import org.jobsite.system.support.SampleFiles;
import org.jobsite.system.support.SystemTest;
import org.jobsite.system.support.Times;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;

/**
 * S2 — Saga_Catalog AccountDeletion happy path (T-SAGA-AccountDeletion-24, reduced to the built
 * modules) across the real host. The seeker confirms deletion over BC-04's REST API; the REAL BC-04
 * publishes #8, its own {@code AccountDeletionStartHandler} starts the process, the relay fans #8
 * out to the real DLS and IAM and to the stand-ins of the five unbuilt purgers, every #46 travels
 * back through the relay to BC-04's {@code AccountDeletionAckHandler}, the seventh ack (IAM, after
 * the 60-minute grace) completes the process and publishes #53 once, and BC-04's own #53
 * subscription marks the seeker DELETED.
 */
class AccountDeletionFanOutSystemTest extends SystemTest {

  private static final String DLS_HANDLER = "document-language.AccountDeletionRequestedSubscriber";
  private static final String IAM_HANDLER = "identity-access.AccountDeletionRequestedSubscriber";
  private static final String START_HANDLER = "job-seeker-profile.AccountDeletionStartHandler";
  private static final String MARK_DELETED =
      "job-seeker-profile.OnAccountDeletionCompletedMarkDeleted";
  private static final List<String> PURGER_SCHEMAS =
      List.of(
          "document_language",
          "identity_access",
          "cv_job_analysis",
          "matching",
          "job_discovery",
          "activity_tracking",
          "application_tracking");

  @Test
  @DisplayName(
      "T-SYS-10 T-SAGA-AccountDeletion-24/18/19 seeker confirms deletion over REST: real BC-04 #8 through the real relay+inbox starts the process, DLS purges the seeker documents and acks, IAM goes PURGE_PENDING and acks only after the 60-min grace, 5 stand-in purgers ack; the 7th ack COMPLETES the process with exactly one #53, the seeker becomes DELETED without personal data; a redelivered #8 has one effect per module; every envelope keeps the request's correlationId")
  void happyPath() throws Exception {
    // Given an active seeker (BC-04 registration → IAM OTP → #45) with a CV and a diploma in DLS
    // (stored through the DocumentStore contract: BC-04's own upload path is blocked by the
    // kernel defect shown in RestHappyPathSystemTest T-SYS-33), and an unrelated employer document
    Login seeker = givenActiveSeeker();
    UUID seekerId = seeker.id().value();
    givenStored(
        OwnerType.JOB_SEEKER, seekerId, DocumentPurpose.CV, "cv.pdf", SampleFiles.pdf("cv"));
    givenStored(
        OwnerType.JOB_SEEKER,
        seekerId,
        DocumentPurpose.SUPPLEMENTARY_DOCUMENT,
        "diploma.pdf",
        SampleFiles.pdf("diploma"));
    List<UUID> seekerDocs = liveDocuments(seekerId);
    assertThat(seekerDocs).hasSize(2);
    DocumentId employerDoc =
        givenStored(
            OwnerType.EMPLOYER,
            UUID.randomUUID(),
            DocumentPurpose.COMPANY_DOCUMENT,
            "registration.pdf",
            SampleFiles.pdf("registration"));
    assertThat(logIn(seeker.email(), PASSWORD).getStatusCode().value()).isEqualTo(201);

    // When the seeker confirms the deletion (US-16) in a journey with a known correlationId
    UUID correlation = UUID.randomUUID();
    ResponseEntity<String> accepted =
        sendJson(
            HttpMethod.POST,
            "/api/v1/job-seekers/me/deletion-request",
            Map.of("confirmed", true),
            seekerHeader(seeker),
            correlation);
    assertThat(accepted.getStatusCode().value()).as(accepted.getBody()).isEqualTo(202);
    Instant t0 = clock.instant();
    assertThat(seekerStatus(seeker.id())).isEqualTo("DELETION_REQUESTED");
    Map<String, Object> request =
        single(
            rows(
                "SELECT event_id, aggregate_id FROM job_seeker_profile.outbox"
                    + " WHERE event_type = 'AccountDeletionRequested' AND aggregate_id = ?",
                seekerId.toString()));
    UUID requestId = (UUID) request.get("event_id");
    assertThat(
            jdbc.sql("SELECT correlation_id FROM job_seeker_profile.outbox WHERE event_id = :e")
                .param("e", requestId)
                .query(UUID.class)
                .single())
        .isEqualTo(correlation);

    // Then BC-04 starts its own process, and every purger's inbox processes #8
    await(Duration.ofSeconds(20))
        .untilAsserted(() -> {
          assertThat(inboxStatus("job_seeker_profile", requestId, START_HANDLER))
              .isEqualTo("PROCESSED");
          assertThat(inboxStatus("document_language", requestId, DLS_HANDLER))
              .isEqualTo("PROCESSED");
          assertThat(inboxStatus("identity_access", requestId, IAM_HANDLER)).isEqualTo("PROCESSED");
          for (String schema : PURGER_SCHEMAS.subList(2, PURGER_SCHEMAS.size())) {
            assertThat(
                    count(
                        "SELECT count(*) FROM "
                            + schema
                            + ".inbox WHERE event_id = ?"
                            + " AND status = 'PROCESSED'",
                        requestId))
                .as(schema)
                .isOne();
          }
        });
    Map<String, Object> process = process(seekerId);
    assertThat(process.get("origin_event_id")).isEqualTo(requestId);
    assertThat(process.get("origin_correlation_id")).isEqualTo(correlation);

    // Six acks arrive (CVA, MR, JD, ACT, APP from the stand-ins, DLS for real); IAM waits
    await(Duration.ofSeconds(20)).until(() -> ackContexts(seekerId).size() == 6);
    assertThat(ackContexts(seekerId))
        .containsExactlyInAnyOrder("CVA", "MR", "JD", "ACT", "APP", "DLS");
    assertThat(process(seekerId).get("state")).isEqualTo("IN_PROGRESS");
    ResponseEntity<String> status =
        get("/api/v1/job-seekers/me/deletion-request", seekerHeader(seeker));
    assertThat(status.getStatusCode().value()).as(status.getBody()).isEqualTo(200);
    assertThat(body(status).path("state").asText()).isEqualTo("IN_PROGRESS");
    assertThat(body(status).path("acknowledgedContexts")).hasSize(6);

    // DLS: the seeker's documents are purged, the employer's document is untouched
    for (UUID id : seekerDocs) {
      assertThat(documentStore.find(new DocumentId(id))).as("purged %s", id).isEmpty();
    }
    assertThat(liveDocuments(seekerId)).isEmpty();
    assertThat(documentStore.find(employerDoc)).isPresent();

    // IAM: PURGE_PENDING, login refused from t0, no IAM ack yet
    assertThat(accountStatus(seeker.id())).isEqualTo("PURGE_PENDING");
    ResponseEntity<String> refused = logIn(seeker.email(), PASSWORD);
    assertThat(refused.getStatusCode().value()).as(refused.getBody()).isNotEqualTo(201);
    assertThat(iamAcks(seekerId)).isEmpty();

    // A redelivery of the same #8 (relay lease expired after delivery, before marking) is deduped
    jdbc.sql(
            "UPDATE job_seeker_profile.outbox SET status = 'PENDING', next_attempt_at = NULL,"
                + " published_at = NULL WHERE event_id = :e")
        .param("e", requestId)
        .update();
    await(Duration.ofSeconds(20)).until(() -> "PUBLISHED".equals(outboxStatus(requestId)));
    for (String schema : PURGER_SCHEMAS) {
      assertThat(count("SELECT count(*) FROM " + schema + ".inbox WHERE event_id = ?", requestId))
          .as(schema)
          .isOne();
    }
    Awaitility.await()
        .during(Duration.ofMillis(1500))
        .atMost(Duration.ofSeconds(5))
        .until(() -> purgeAcksPublished(seekerId) == 6 && ackContexts(seekerId).size() == 6);

    // After 59 minutes the IAM purge scheduler has not purged yet
    clock.advance(Duration.ofMinutes(59));
    Awaitility.await()
        .during(Duration.ofMillis(2500))
        .atMost(Duration.ofSeconds(6))
        .until(() -> "PURGE_PENDING".equals(accountStatus(seeker.id())));
    assertThat(iamAcks(seekerId)).isEmpty();
    assertThat(process(seekerId).get("state")).isEqualTo("IN_PROGRESS");

    // At t0 + 60 min IAM purges and acks; the 7th ack completes the process; #53 → DELETED
    clock.advance(Duration.ofMinutes(1));
    await(Duration.ofSeconds(30))
        .untilAsserted(() -> {
          assertThat(accountStatus(seeker.id())).isEqualTo("PURGED");
          assertThat(process(seekerId).get("state")).isEqualTo("COMPLETED");
          assertThat(seekerStatus(seeker.id())).isEqualTo("DELETED");
        });
    assertThat(ackContexts(seekerId))
        .containsExactlyInAnyOrder("CVA", "MR", "JD", "ACT", "APP", "DLS", "IAM");
    List<Map<String, Object>> completed =
        rows(
            "SELECT event_id, correlation_id, payload::text AS payload"
                + " FROM job_seeker_profile.outbox"
                + " WHERE event_type = 'AccountDeletionCompleted' AND aggregate_id = ?",
            seekerId.toString());
    assertThat(completed).as("#53 exactly once").hasSize(1);
    assertThat(completed.get(0).get("correlation_id")).isEqualTo(correlation);
    UUID completedId = (UUID) completed.get(0).get("event_id");
    await(Duration.ofSeconds(20))
        .until(
            () -> "PROCESSED".equals(inboxStatus("job_seeker_profile", completedId, MARK_DELETED)));

    // INV-BC04-15: no personal data left in BC-04; IAM contact erased
    Map<String, Object> deleted =
        single(
            rows(
                "SELECT first_name, last_name, email, mobile, gender FROM job_seeker_profile.job_seeker"
                    + " WHERE id = ?",
                seekerId));
    assertThat(deleted.values()).allMatch(v -> v == null);
    assertThat(
            count(
                "SELECT count(*) FROM job_seeker_profile.resume WHERE job_seeker_id = ?", seekerId))
        .isZero();
    Map<String, Object> purged =
        single(
            rows(
                "SELECT email, mobile, purge_due_at FROM identity_access.user_account"
                    + " WHERE user_account_id = ?",
                seekerId));
    assertThat(purged.get("email")).isNull();
    assertThat(purged.get("mobile")).isNull();
    assertThat(Times.toInstant(purged.get("purge_due_at")))
        .as("grace starts at the #8 handling time")
        .isEqualTo(t0.plus(Duration.ofMinutes(60)));

    // Every #46 is caused by this #8 and carries the journey's correlationId; no PII in the IAM ack
    List<Map<String, Object>> acks = allAckEnvelopes(seekerId);
    assertThat(acks).hasSize(7);
    assertThat(acks)
        .allSatisfy(a -> {
          assertThat(a.get("correlation_id")).isEqualTo(correlation);
          assertThat(a.get("causation_id")).isEqualTo(requestId);
          assertThat((String) a.get("payload")).doesNotContain(seeker.email(), seeker.mobile());
        });
  }

  // ---------------------------------------------------------------- helpers

  private List<UUID> liveDocuments(UUID seekerId) {
    return jdbc.sql(
            "SELECT document_id FROM document_language.document"
                + " WHERE owner_id = :o AND deleted_at IS NULL")
        .param("o", seekerId)
        .query(UUID.class)
        .list();
  }

  private String outboxStatus(UUID eventId) {
    return jdbc.sql("SELECT status FROM job_seeker_profile.outbox WHERE event_id = :e")
        .param("e", eventId)
        .query(String.class)
        .single();
  }

  private Map<String, Object> process(UUID seekerId) {
    return single(
        rows(
            "SELECT * FROM job_seeker_profile.account_deletion WHERE job_seeker_id = ?", seekerId));
  }

  /** Contexts recorded by BC-04's AccountDeletion process manager. */
  private List<String> ackContexts(UUID seekerId) {
    return jdbc.sql(
            "SELECT context FROM job_seeker_profile.account_deletion_ack WHERE job_seeker_id = :s")
        .param("s", seekerId)
        .query(String.class)
        .list();
  }

  private List<Map<String, Object>> iamAcks(UUID seekerId) {
    return rows(
        "SELECT event_id FROM identity_access.outbox"
            + " WHERE event_type = 'SeekerDataPurged' AND aggregate_id = ?",
        seekerId.toString());
  }

  /** #46 rows published by every purger except IAM. */
  private long purgeAcksPublished(UUID seekerId) {
    long n = 0;
    for (String schema : PURGER_SCHEMAS) {
      if (!schema.equals("identity_access")) {
        n +=
            count(
                "SELECT count(*) FROM "
                    + schema
                    + ".outbox"
                    + " WHERE event_type = 'SeekerDataPurged' AND aggregate_id = ?",
                seekerId.toString());
      }
    }
    return n;
  }

  private List<Map<String, Object>> allAckEnvelopes(UUID seekerId) {
    List<Map<String, Object>> all = new java.util.ArrayList<>();
    for (String schema : PURGER_SCHEMAS) {
      all.addAll(
          rows(
              "SELECT correlation_id, causation_id, payload::text AS payload FROM "
                  + schema
                  + ".outbox WHERE event_type = 'SeekerDataPurged' AND aggregate_id = ?",
              seekerId.toString()));
    }
    return all;
  }

  private static Map<String, Object> single(List<Map<String, Object>> rows) {
    assertThat(rows).hasSize(1);
    return rows.get(0);
  }
}
