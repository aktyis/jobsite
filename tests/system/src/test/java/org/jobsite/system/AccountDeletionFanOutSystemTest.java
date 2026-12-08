package org.jobsite.system;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.awaitility.Awaitility;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.documentlanguage.contracts.api.DocumentPurpose;
import org.jobsite.documentlanguage.contracts.api.OwnerType;
import org.jobsite.jobseekerprofile.contracts.events.AccountDeletionRequested;
import org.jobsite.system.support.SampleFiles;
import org.jobsite.system.support.SystemTest;
import org.jobsite.system.support.UpstreamStandIns;
import org.jobsite.system.support.UpstreamStandIns.PublishAsJobSeekerProfile;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;

/**
 * S2 — Saga_Catalog AccountDeletion steps 1, 3f, 3g-i, 3g-ii and 4 (arrival only) across the real
 * host: #8 is appended to the BC-04 outbox (stand-in, frozen {@code contracts.events} record), the
 * REAL relay fans it out to the DLS and IAM inboxes, both consumers act, and both #46 acks travel
 * back through the relay to the BC-04 inbox with the journey's correlationId (T-SAGA-AD-18, 19).
 */
class AccountDeletionFanOutSystemTest extends SystemTest {

  private static final String DLS_HANDLER = "document-language.AccountDeletionRequestedSubscriber";
  private static final String IAM_HANDLER = "identity-access.AccountDeletionRequestedSubscriber";

  @Test
  @DisplayName(
      "T-SYS-10 T-SAGA-AccountDeletion-18/19 #8 from BC-04's outbox through the real relay+inbox: DLS purges the seeker's documents and acks #46(DLS); IAM goes PURGE_PENDING, refuses login, acks #46(IAM) only after the 60-min grace; a redelivered #8 (same eventId) has one effect per module; both acks reach BC-04 with the same correlationId")
  void fanOut() {
    // Given an active seeker with documents in DLS (MinIO) and an unrelated employer document
    Login seeker = givenActiveSeeker();
    UUID seekerId = seeker.id().value();
    List<DocumentId> seekerDocs =
        List.of(
            givenStored(
                OwnerType.JOB_SEEKER,
                seekerId,
                DocumentPurpose.CV,
                "cv.pdf",
                SampleFiles.pdf("cv")),
            givenStored(
                OwnerType.JOB_SEEKER,
                seekerId,
                DocumentPurpose.SUPPLEMENTARY_DOCUMENT,
                "diploma.pdf",
                SampleFiles.pdf("diploma")));
    DocumentId employerDoc =
        givenStored(
            OwnerType.EMPLOYER,
            UUID.randomUUID(),
            DocumentPurpose.COMPANY_DOCUMENT,
            "registration.pdf",
            SampleFiles.pdf("registration"));
    assertThat(logIn(seeker.email(), PASSWORD).getStatusCode().value()).isEqualTo(201);
    Instant t0 = clock.instant();

    // When BC-04 publishes #8 (RequestAccountDeletion) in a new journey
    UUID correlation = UUID.randomUUID();
    publish(
        new PublishAsJobSeekerProfile(
            new AccountDeletionRequested(JobSeekerId.forUserAccount(seeker.id()), t0)),
        correlation);
    Map<String, Object> request =
        single(
            rows(
                "SELECT event_id, event_type, aggregate_id FROM job_seeker_profile.outbox"
                    + " WHERE correlation_id = ?",
                correlation));
    UUID requestId = (UUID) request.get("event_id");
    assertThat(request.get("event_type")).isEqualTo("AccountDeletionRequested");
    assertThat(request.get("aggregate_id")).isEqualTo(seekerId.toString());

    // Then the relay delivers it to both subscribers and marks it PUBLISHED
    await(Duration.ofSeconds(20))
        .untilAsserted(() -> {
          assertThat(inboxStatus("document_language", requestId, DLS_HANDLER))
              .isEqualTo("PROCESSED");
          assertThat(inboxStatus("identity_access", requestId, IAM_HANDLER)).isEqualTo("PROCESSED");
          assertThat(outboxStatus(requestId)).isEqualTo("PUBLISHED");
        });

    // DLS: documents purged, employer document untouched, #46(DLS) acked and arrived at BC-04
    for (DocumentId id : seekerDocs) {
      assertThat(documentStore.find(id)).as("purged %s", id).isEmpty();
      assertThat(
              count(
                  "SELECT count(*) FROM document_language.document"
                      + " WHERE document_id = ? AND deleted_at IS NOT NULL",
                  id.value()))
          .isOne();
    }
    assertThat(documentStore.find(employerDoc)).isPresent();
    await(Duration.ofSeconds(20)).until(() -> acks(seekerId).size() == 1);
    assertThat(acks(seekerId))
        .singleElement()
        .satisfies(a -> {
          assertThat(a.get("purge_context")).isEqualTo("DLS");
          assertThat(a.get("correlation_id")).isEqualTo(correlation);
          assertThat(a.get("causation_id")).isEqualTo(requestId);
        });

    // IAM: PURGE_PENDING, login refused from t0, no ack yet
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
    assertThat(count("SELECT count(*) FROM document_language.inbox WHERE event_id = ?", requestId))
        .isOne();
    assertThat(count("SELECT count(*) FROM identity_access.inbox WHERE event_id = ?", requestId))
        .isOne();
    Awaitility.await()
        .during(Duration.ofMillis(1500))
        .atMost(Duration.ofSeconds(5))
        .until(() -> dlsAcks(seekerId).size() == 1 && acks(seekerId).size() == 1);

    // After 59 minutes the purge scheduler (every 1 s here) has not purged yet
    clock.advance(Duration.ofMinutes(59));
    Awaitility.await()
        .during(Duration.ofMillis(2500))
        .atMost(Duration.ofSeconds(6))
        .until(() -> "PURGE_PENDING".equals(accountStatus(seeker.id())));
    assertThat(iamAcks(seekerId)).isEmpty();

    // At t0 + 60 min the real scheduler purges and acks #46(IAM) once; it reaches BC-04
    clock.advance(Duration.ofMinutes(1));
    await(Duration.ofSeconds(20))
        .untilAsserted(() -> {
          assertThat(accountStatus(seeker.id())).isEqualTo("PURGED");
          assertThat(acks(seekerId)).hasSize(2);
        });
    assertThat(iamAcks(seekerId))
        .singleElement()
        .satisfies(a -> {
          assertThat(a.get("correlation_id")).isEqualTo(correlation);
          assertThat(a.get("causation_id")).isEqualTo(requestId);
          assertThat(a.get("aggregate_type")).isEqualTo("JobSeeker");
          assertThat((String) a.get("payload"))
              .contains("IAM")
              .doesNotContain(seeker.email(), seeker.mobile());
        });
    Map<String, Object> purged =
        single(
            rows(
                "SELECT email, mobile, purge_due_at FROM identity_access.user_account"
                    + " WHERE user_account_id = ?",
                seekerId));
    assertThat(purged.get("email")).isNull();
    assertThat(purged.get("mobile")).isNull();
    assertThat(toInstant(purged.get("purge_due_at"))).isEqualTo(t0.plus(Duration.ofMinutes(60)));
    assertThat(acks(seekerId))
        .extracting(a -> a.get("purge_context"))
        .containsExactlyInAnyOrder("DLS", "IAM");
    assertThat(acks(seekerId))
        .allSatisfy(a -> {
          assertThat(a.get("correlation_id")).isEqualTo(correlation);
          assertThat(a.get("causation_id")).isEqualTo(requestId);
        });
  }

  private String outboxStatus(UUID eventId) {
    return jdbc.sql("SELECT status FROM job_seeker_profile.outbox WHERE event_id = :e")
        .param("e", eventId)
        .query(String.class)
        .single();
  }

  /** #46 rows recorded by the BC-04 stand-in's inbox handler. */
  private List<Map<String, Object>> acks(UUID seekerId) {
    return rows(
        "SELECT a.purge_context, a.correlation_id, a.causation_id"
            + " FROM job_seeker_profile.purge_ack a"
            + " JOIN job_seeker_profile.inbox i ON i.event_id = a.event_id"
            + " AND i.handler_name = '"
            + UpstreamStandIns.ACK_RECORDER
            + "' AND i.status = 'PROCESSED'"
            + " WHERE a.job_seeker_id = ?",
        seekerId);
  }

  private List<Map<String, Object>> dlsAcks(UUID seekerId) {
    return rows(
        "SELECT event_id FROM document_language.outbox"
            + " WHERE event_type = 'SeekerDataPurged' AND aggregate_id = ?",
        seekerId.toString());
  }

  private List<Map<String, Object>> iamAcks(UUID seekerId) {
    return rows(
        "SELECT correlation_id, causation_id, aggregate_type, payload::text AS payload"
            + " FROM identity_access.outbox"
            + " WHERE event_type = 'SeekerDataPurged' AND aggregate_id = ?",
        seekerId.toString());
  }

  private static Map<String, Object> single(List<Map<String, Object>> rows) {
    assertThat(rows).hasSize(1);
    return rows.get(0);
  }

  private static Instant toInstant(Object value) {
    if (value instanceof Timestamp ts) {
      return ts.toInstant();
    }
    if (value instanceof OffsetDateTime odt) {
      return odt.toInstant();
    }
    throw new AssertionError("unexpected timestamptz value " + value);
  }
}
