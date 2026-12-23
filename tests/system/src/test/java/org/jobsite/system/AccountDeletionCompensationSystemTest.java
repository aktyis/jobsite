package org.jobsite.system;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.awaitility.Awaitility;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.jobseekerprofile.contracts.events.PurgeContext;
import org.jobsite.jobseekerprofile.contracts.events.SeekerDataPurged;
import org.jobsite.system.support.PurgeFaults;
import org.jobsite.system.support.SystemTest;
import org.jobsite.system.support.Times;
import org.jobsite.system.support.UpstreamStandIns;
import org.jobsite.system.support.UpstreamStandIns.PublishAsMatching;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalManagementPort;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;

/**
 * S2b — Saga_Catalog AccountDeletion §2.3 failure, compensation, timeout and escalation paths
 * across the real host: real BC-04 process manager and reconciler, real BC-01 and BC-03 purgers,
 * the five unbuilt purgers as stand-ins with injected faults ({@link PurgeFaults}); every message
 * goes through the real outbox relay and inbox. Time is moved with the shared {@code MutableClock}.
 */
class AccountDeletionCompensationSystemTest extends SystemTest {

  private static final String ACK_HANDLER = "job-seeker-profile.AccountDeletionAckHandler";
  private static final Duration ACK_TIMEOUT = Duration.ofHours(72);

  @Autowired PurgeFaults faults;
  @LocalManagementPort int managementPort;

  @Test
  @DisplayName(
      "T-SYS-11 T-SAGA-AccountDeletion-06 an ack (#46 MR) that reaches BC-04 before its own #8 started the process fails UNAVAILABLE (JOB_SEEKER_PROFILE_DELETION_NOT_FOUND) and is retried, never REJECTED; after the seeker's deletion starts, the retried ack is recorded, the MR ack of the real #8 waits behind it (same source module and aggregate) and is ignored as a duplicate; the process completes with one #53")
  void ackBeforeStartIsRetried() {
    Login seeker = givenActiveSeeker();
    UUID seekerId = seeker.id().value();

    // Given an MR ack for the seeker, published before any deletion was requested
    UUID early = UUID.randomUUID();
    publish(
        new PublishAsMatching(
            new SeekerDataPurged(
                JobSeekerId.forUserAccount(seeker.id()), PurgeContext.MR, clock.instant())),
        early);
    UUID earlyAck = outboxEventByCorrelation("matching", early);
    await(Duration.ofSeconds(20))
        .until(() -> "FAILED".equals(inboxStatus("job_seeker_profile", earlyAck, ACK_HANDLER)));
    assertThat(inboxRow("job_seeker_profile", earlyAck, ACK_HANDLER).get("last_error").toString())
        .contains("JOB_SEEKER_PROFILE_DELETION_NOT_FOUND");

    // When the seeker requests deletion, and the early ack's retry falls due (backoff 1 s)
    UUID correlation = UUID.randomUUID();
    requestDeletion(seeker, correlation);
    await(Duration.ofSeconds(20)).until(() -> processState(seekerId) != null);
    clock.advance(Duration.ofSeconds(2));

    // Then the early ack is recorded as MR's acknowledgment
    await(Duration.ofSeconds(20))
        .until(() -> "PROCESSED".equals(inboxStatus("job_seeker_profile", earlyAck, ACK_HANDLER)));
    await(Duration.ofSeconds(20)).until(() -> ackContexts(seekerId).size() == 6);
    assertThat(
            jdbc.sql(
                    "SELECT source_event_id FROM job_seeker_profile.account_deletion_ack"
                        + " WHERE job_seeker_id = :s AND context = 'MR'")
                .param("s", seekerId)
                .query(UUID.class)
                .single())
        .isEqualTo(earlyAck);

    // And the MR ack of the real #8 is processed too (ignored as a duplicate)
    await(Duration.ofSeconds(20))
        .until(() ->
            count(
                    "SELECT count(*) FROM job_seeker_profile.inbox i JOIN matching.outbox o"
                        + " ON o.event_id = i.event_id WHERE i.handler_name = ?"
                        + " AND i.status = 'PROCESSED' AND o.aggregate_id = ?",
                    ACK_HANDLER,
                    seekerId.toString())
                == 2);

    // And after the IAM grace the process completes once
    clock.advance(Duration.ofMinutes(60));
    awaitDeleted(seekerId);
    assertThat(completedEvents(seekerId)).isOne();
  }

  @Test
  @DisplayName(
      "T-SYS-12 T-SAGA-AccountDeletion-25/07 APP's #8 handler returns a business Failure once (inbox REJECTED, no ack): the process stays IN_PROGRESS with APP missing; at requestedAt + 72 h the real reconciler sets STALLED and re-publishes #8 (new eventId, original correlationId, causationId = original #8, retryCount 1); APP then acks, the process COMPLETES with exactly one #53 and the seeker is DELETED; duplicate re-acks of the other purgers change nothing")
  void rejectedPurgeIsRecoveredByRepublish() {
    Login seeker = givenActiveSeeker();
    UUID seekerId = seeker.id().value();
    faults.rejectOnce(PurgeContext.APP, seekerId);

    UUID correlation = UUID.randomUUID();
    requestDeletion(seeker, correlation);
    UUID origin = deletionRequests(seekerId).get(0);
    Instant requestedAt = Times.toInstant(process(seekerId).get("requested_at"));
    String appHandler = UpstreamStandIns.purgeHandler(UpstreamStandIns.APPLICATION_TRACKING);

    // The APP stand-in rejects: REJECTED (never retried), no APP ack
    await(Duration.ofSeconds(20))
        .until(() -> "REJECTED".equals(inboxStatus("application_tracking", origin, appHandler)));
    assertThat(inboxRow("application_tracking", origin, appHandler).get("last_error").toString())
        .contains("SYSTEM_TEST_PURGE_REJECTED");
    await(Duration.ofSeconds(20)).until(() -> ackContexts(seekerId).size() == 5);

    // After the IAM grace: six acks, APP still missing, nothing completes
    clock.advance(Duration.ofMinutes(60));
    await(Duration.ofSeconds(20)).until(() -> ackContexts(seekerId).size() == 6);
    assertThat(ackContexts(seekerId)).doesNotContain("APP");
    Awaitility.await()
        .during(Duration.ofSeconds(2))
        .atMost(Duration.ofSeconds(5))
        .until(() -> "IN_PROGRESS".equals(processState(seekerId)));

    // When the ack timeout passes, the reconciler (every 1 s here) stalls and re-publishes #8
    clock.set(requestedAt.plus(ACK_TIMEOUT).plus(Duration.ofMinutes(1)));

    // Then APP acks the re-published #8 and the process completes
    awaitDeleted(seekerId);
    assertThat(ackContexts(seekerId))
        .containsExactlyInAnyOrder("CVA", "MR", "JD", "ACT", "APP", "IAM", "DLS");
    Map<String, Object> p = process(seekerId);
    assertThat(((Number) p.get("retry_count")).intValue()).isOne();
    assertThat(p.get("last_retry_at")).isNotNull();
    List<UUID> requests = deletionRequests(seekerId);
    assertThat(requests).hasSize(2);
    UUID republished = requests.get(1);
    Map<String, Object> envelope =
        single(
            rows(
                "SELECT correlation_id, causation_id FROM job_seeker_profile.outbox"
                    + " WHERE event_id = ?",
                republished));
    assertThat(envelope.get("correlation_id")).isEqualTo(correlation);
    assertThat(envelope.get("causation_id")).isEqualTo(origin);
    assertThat(inboxStatus("application_tracking", republished, appHandler)).isEqualTo("PROCESSED");
    assertThat(completedEvents(seekerId)).isOne();
  }

  @Test
  @DisplayName(
      "T-SYS-13 T-SAGA-AccountDeletion-26/09 APP's #8 handler throws until its inbox row is DEAD (10 attempts, kernel backoff); the reconciler's re-published #8 waits behind the DEAD row (K-63) even after the fault is gone, the process is STALLED and, 7 days after the request, escalated once and listed with missingContexts=[APP] by GET /api/v1/admin/account-deletions?state=STALLED; an ADMIN replays the DEAD row through /actuator/inbox, APP acks and the process completes with one #53")
  void deadPurgeNeedsReplay() throws Exception {
    Login seeker = givenActiveSeeker();
    UUID seekerId = seeker.id().value();
    faults.failAlways(PurgeContext.APP, seekerId);
    String appHandler = UpstreamStandIns.purgeHandler(UpstreamStandIns.APPLICATION_TRACKING);

    UUID correlation = UUID.randomUUID();
    requestDeletion(seeker, correlation);
    UUID origin = deletionRequests(seekerId).get(0);
    Instant requestedAt = Times.toInstant(process(seekerId).get("requested_at"));

    // APP fails on every attempt; the kernel retries until the row is DEAD
    await(Duration.ofSeconds(20))
        .until(() -> "FAILED".equals(inboxStatus("application_tracking", origin, appHandler)));
    for (int i = 0;
        i < 15 && !"DEAD".equals(inboxStatus("application_tracking", origin, appHandler));
        i++) {
      int before = attempts("application_tracking", origin, appHandler);
      clock.advance(Duration.ofMinutes(11));
      await(Duration.ofSeconds(20))
          .until(() ->
              attempts("application_tracking", origin, appHandler) > before
                  || "DEAD".equals(inboxStatus("application_tracking", origin, appHandler)));
    }
    assertThat(inboxStatus("application_tracking", origin, appHandler)).isEqualTo("DEAD");
    assertThat(attempts("application_tracking", origin, appHandler)).isEqualTo(10);
    await(Duration.ofSeconds(20)).until(() -> ackContexts(seekerId).size() == 6);
    assertThat(ackContexts(seekerId)).doesNotContain("APP");

    // The fault is gone, but the re-published #8 waits behind the DEAD row (KF-4 / K-63)
    faults.clear(PurgeContext.APP, seekerId);
    clock.set(requestedAt.plus(ACK_TIMEOUT).plus(Duration.ofMinutes(1)));
    await(Duration.ofSeconds(20)).until(() -> deletionRequests(seekerId).size() == 2);
    UUID republished = deletionRequests(seekerId).get(1);
    await(Duration.ofSeconds(20))
        .until(() -> inboxStatus("application_tracking", republished, appHandler) != null);
    Awaitility.await()
        .during(Duration.ofSeconds(2))
        .atMost(Duration.ofSeconds(5))
        .until(() ->
            !"PROCESSED".equals(inboxStatus("application_tracking", republished, appHandler))
                && "STALLED".equals(processState(seekerId)));

    // At requestedAt + 7 days the process is escalated once and visible to an ADMIN
    clock.set(requestedAt.plus(Duration.ofDays(7)).plus(Duration.ofMinutes(1)));
    await(Duration.ofSeconds(20)).until(() -> process(seekerId).get("escalated_at") != null);
    Object escalatedAt = process(seekerId).get("escalated_at");
    ResponseEntity<String> stalled =
        get("/api/v1/admin/account-deletions?state=STALLED&size=100", adminHeader());
    assertThat(stalled.getStatusCode().value()).as(stalled.getBody()).isEqualTo(200);
    JsonNode row = null;
    for (JsonNode item : body(stalled).path("items")) {
      if (item.path("jobSeekerId").asText().equals(seekerId.toString())) {
        row = item;
      }
    }
    assertThat(row).as("STALLED process listed for the ADMIN").isNotNull();
    assertThat(row.path("missingContexts")).hasSize(1);
    assertThat(row.path("missingContexts").get(0).asText()).isEqualTo("APP");
    assertThat(row.path("escalatedAt").isNull()).isFalse();
    assertThat(row.path("retryCount").asInt()).isGreaterThanOrEqualTo(2);
    Awaitility.await()
        .during(Duration.ofSeconds(2))
        .atMost(Duration.ofSeconds(5))
        .until(() -> escalatedAt.equals(process(seekerId).get("escalated_at")));

    // When an ADMIN replays the DEAD row through the dead-letter tool
    HttpHeaders headers = new HttpHeaders();
    headers.set(STUB_HEADER, adminHeader());
    ResponseEntity<String> replayed =
        http.exchange(
            "http://localhost:"
                + managementPort
                + "/actuator/inbox/application-tracking/"
                + origin
                + "/"
                + appHandler
                + "/replay",
            HttpMethod.POST,
            new HttpEntity<>(headers),
            String.class);
    assertThat(replayed.getStatusCode().value()).as(replayed.getBody()).isEqualTo(200);

    // Then APP acks, the waiting re-publishes are processed, and the process completes once
    awaitDeleted(seekerId);
    assertThat(inboxStatus("application_tracking", origin, appHandler)).isEqualTo("PROCESSED");
    await(Duration.ofSeconds(20))
        .until(
            () -> "PROCESSED".equals(inboxStatus("application_tracking", republished, appHandler)));
    assertThat(ackContexts(seekerId))
        .containsExactlyInAnyOrder("CVA", "MR", "JD", "ACT", "APP", "IAM", "DLS");
    assertThat(completedEvents(seekerId)).isOne();
    assertThat(process(seekerId).get("escalated_at")).isEqualTo(escalatedAt);
  }

  // ---------------------------------------------------------------- helpers

  private void requestDeletion(Login seeker, UUID correlation) {
    ResponseEntity<String> accepted =
        sendJson(
            HttpMethod.POST,
            "/api/v1/job-seekers/me/deletion-request",
            Map.of("confirmed", true),
            seekerHeader(seeker),
            correlation);
    assertThat(accepted.getStatusCode().value()).as(accepted.getBody()).isEqualTo(202);
    await(Duration.ofSeconds(20)).until(() -> processState(seeker.id().value()) != null);
  }

  private void awaitDeleted(UUID seekerId) {
    await(Duration.ofSeconds(30))
        .untilAsserted(() -> {
          assertThat(processState(seekerId)).isEqualTo("COMPLETED");
          assertThat(
                  seekerStatus(new org.jobsite.buildingblocks.sharedkernel.UserAccountId(seekerId)))
              .isEqualTo("DELETED");
        });
  }

  private UUID outboxEventByCorrelation(String schema, UUID correlation) {
    return jdbc.sql("SELECT event_id FROM " + schema + ".outbox WHERE correlation_id = :c")
        .param("c", correlation)
        .query(UUID.class)
        .single();
  }

  /** #8 rows of the seeker in BC-04's outbox, oldest first. */
  private List<UUID> deletionRequests(UUID seekerId) {
    return jdbc.sql(
            "SELECT event_id FROM job_seeker_profile.outbox"
                + " WHERE event_type = 'AccountDeletionRequested' AND aggregate_id = :s"
                + " ORDER BY position")
        .param("s", seekerId.toString())
        .query(UUID.class)
        .list();
  }

  private long completedEvents(UUID seekerId) {
    return count(
        "SELECT count(*) FROM job_seeker_profile.outbox"
            + " WHERE event_type = 'AccountDeletionCompleted' AND aggregate_id = ?",
        seekerId.toString());
  }

  private Map<String, Object> process(UUID seekerId) {
    return single(
        rows(
            "SELECT * FROM job_seeker_profile.account_deletion WHERE job_seeker_id = ?", seekerId));
  }

  private String processState(UUID seekerId) {
    List<String> s =
        jdbc.sql("SELECT state FROM job_seeker_profile.account_deletion WHERE job_seeker_id = :s")
            .param("s", seekerId)
            .query(String.class)
            .list();
    return s.isEmpty() ? null : s.get(0);
  }

  private List<String> ackContexts(UUID seekerId) {
    return jdbc.sql(
            "SELECT context FROM job_seeker_profile.account_deletion_ack WHERE job_seeker_id = :s")
        .param("s", seekerId)
        .query(String.class)
        .list();
  }

  private Map<String, Object> inboxRow(String schema, UUID eventId, String handler) {
    return single(
        rows(
            "SELECT status, attempts, last_error FROM "
                + schema
                + ".inbox WHERE event_id = ? AND handler_name = ?",
            eventId,
            handler));
  }

  private int attempts(String schema, UUID eventId, String handler) {
    return ((Number) inboxRow(schema, eventId, handler).get("attempts")).intValue();
  }

  private static Map<String, Object> single(List<Map<String, Object>> rows) {
    assertThat(rows).hasSize(1);
    return rows.get(0);
  }
}
