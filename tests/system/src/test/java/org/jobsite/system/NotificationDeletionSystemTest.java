package org.jobsite.system;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.jobseekerprofile.contracts.events.PurgeContext;
import org.jobsite.matching.contracts.events.MatchGenerated;
import org.jobsite.notification.application.subscriber.OnAccountDeletionCompleted;
import org.jobsite.notification.application.subscriber.OnAccountDeletionRequested;
import org.jobsite.notification.application.subscriber.OnMatchGenerated;
import org.jobsite.notification.domain.model.NotificationType;
import org.jobsite.notification.domain.port.UnsubscribeTokens;
import org.jobsite.system.support.NotificationFixtures;
import org.jobsite.system.support.PurgeFaults;
import org.jobsite.system.support.Times;
import org.jobsite.system.support.UpstreamStandIns.PublishAsMatching;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;

/**
 * Wave 7: BC-15 in the AccountDeletion saga (Saga_Catalog T-SAGA-AccountDeletion-24, -25, -27, P07
 * tombstone) with the real BC-04 process manager, the real purgers and the real IAM grace period.
 * BC-15 consumes #8 and #53 but is not a purge context: the saga still needs exactly seven acks.
 */
class NotificationDeletionSystemTest extends NotificationFixtures {

  private static final Duration ACK_TIMEOUT = Duration.ofHours(72);
  private static final List<String> SEVEN = List.of("CVA", "MR", "JD", "ACT", "APP", "IAM", "DLS");
  private static final String APPLICATIONS = "/api/v1/job-seekers/me/applications";

  @Autowired PurgeFaults faults;
  @Autowired UnsubscribeTokens tokens;

  @Test
  @DisplayName(
      "T-SYS-108 T-SAGA-AccountDeletion-24/27 P07 a seeker with an in-app item, a preference and a digest item confirms deletion: BC-15 snapshots the verified address, queues and DELIVERS the mandatory request-received mail from the snapshot (masked log), purges the seeker's preferences, in-app items and digest items; the tombstone drops a later event (#14 published after #8: inbox PROCESSED, no row created) and an unsubscribe token of the deleted seeker is accepted without writing a preference row; BC-15 sends no ack (the saga still needs exactly the seven acks); after the IAM grace #53 produces the final mail from the snapshot although IAM has erased the contact, then the snapshot is erased and the delivery log is anonymised")
  void deletionSagaHappyPath() throws Exception {
    Codes codes = givenPublishedTaxonomy();
    Employer acme = givenMailableEmployer();
    UUID job = givenActivePosting(acme, postingBody(codes, "Deleted Notice", codes.skillA()));
    Login seeker = givenMailableSeeker();
    UUID seekerId = seeker.id().value();
    String h = seekerHeader(seeker);
    assertThat(
            putJson(
                    "/api/v1/notification-preferences/me",
                    Map.of(
                        "types",
                        List.of(
                            Map.of(
                                "type",
                                "APPLICATION_CONFIRMATION",
                                "emailEnabled",
                                true,
                                "inAppEnabled",
                                true,
                                "emailFrequency",
                                "DIGEST"))),
                    h)
                .getStatusCode()
                .value())
        .isEqualTo(200);
    assertThat(postJson(APPLICATIONS, Map.of("jobPostingId", job), h).getStatusCode().value())
        .isEqualTo(201);
    await(Duration.ofSeconds(30))
        .until(() ->
            inAppCount(seekerId, "APPLICATION_CONFIRMATION") == 1
                && count(
                        "SELECT count(*) FROM notification.digest_item WHERE recipient_id = ?",
                        seekerId)
                    == 1);
    assertThat(notificationRows(seekerId)).as("rows before the request").isGreaterThanOrEqualTo(3);
    String token = tokens.issue(seeker.id(), NotificationType.APPLICATION_STATUS_CHANGED);

    // Positive control: the same event shape for a LIVE seeker produces an in-app item and a digest
    // item
    Login live = givenMailableSeeker();
    UUID liveId = live.id().value();
    publish(
        new PublishAsMatching(
            new MatchGenerated(
                UUID.randomUUID().toString(),
                JobSeekerId.forUserAccount(live.id()),
                new JobPostingId(job),
                88)),
        UUID.randomUUID());
    await(Duration.ofSeconds(30)).until(() -> inAppCount(liveId, "NEW_MATCH") == 1);
    await(Duration.ofSeconds(30))
        .until(() ->
            count(
                    "SELECT count(*) FROM notification.digest_item WHERE recipient_id = ?"
                        + " AND notification_type = 'NEW_MATCH'",
                    liveId)
                == 1);

    // When the seeker confirms the deletion
    UUID correlation = UUID.randomUUID();
    requestDeletion(seeker, correlation);
    UUID requested = deletionRequests(seekerId).get(0);
    await(Duration.ofSeconds(30))
        .untilAsserted(() ->
            assertThat(notificationInbox(requested, OnAccountDeletionRequested.NAME))
                .isEqualTo("PROCESSED"));

    // Then the mandatory request-received mail is delivered from the snapshot (masked log only)
    awaitDelivered(seekerId, "ACCOUNT_DELETION_CONFIRMATION", "EMAIL");
    List<Map<String, Object>> request = deliveries(seekerId, "ACCOUNT_DELETION_CONFIRMATION");
    assertThat(request).hasSize(1);
    assertThat(request.get(0).get("contact_source")).isEqualTo("DELETION_SNAPSHOT");
    assertThat((String) request.get(0).get("masked_address")).doesNotContain(seeker.email());
    Map<String, Object> snapshot = snapshot(seekerId);
    assertThat(snapshot.get("email")).isEqualTo(seeker.email());
    assertThat(snapshot.get("request_delivery_id")).isEqualTo(request.get(0).get("id"));
    assertThat(snapshot.get("erased_at")).isNull();

    // and the seeker's personal rows are purged; nothing else was queued for the seeker
    assertThat(notificationRows(seekerId)).as("purged by #8").isZero();
    assertThat(
            count(
                "SELECT count(*) FROM notification.delivery WHERE recipient_id = ?"
                    + " AND notification_type <> 'ACCOUNT_DELETION_CONFIRMATION' AND status = 'PENDING'",
                seekerId))
        .isZero();

    // P07 tombstone: an event for the deleted seeker after #8 creates nothing
    UUID late = UUID.randomUUID();
    publish(
        new PublishAsMatching(
            new MatchGenerated(
                UUID.randomUUID().toString(),
                JobSeekerId.forUserAccount(seeker.id()),
                new JobPostingId(job),
                88)),
        late);
    UUID lateEvent = outboxEventByCorrelation("matching", late);
    await(Duration.ofSeconds(30))
        .untilAsserted(() ->
            assertThat(notificationInbox(lateEvent, OnMatchGenerated.NAME)).isEqualTo("PROCESSED"));
    assertThat(notificationRows(seekerId)).as("tombstone: nothing created").isZero();
    assertThat(deliveries(seekerId, "NEW_MATCH")).isEmpty();
    assertThat(inAppCount(seekerId, "NEW_MATCH")).isZero();

    // the unsubscribe link of an older mail of the deleted seeker writes no preference row
    assertThat(
            postJson("/api/v1/notification-unsubscribes", Map.of("token", token), null)
                .getStatusCode()
                .value())
        .isEqualTo(204);
    assertThat(notificationRows(seekerId)).as("no preference row for a deleted seeker").isZero();

    // A redelivered #8 changes nothing: the relay publishes it a second time (status PENDING, then
    // PUBLISHED again),
    // BC-15's inbox keeps its one row, and still exactly one request mail exists, DELIVERED
    jdbc.sql(
            "UPDATE job_seeker_profile.outbox SET status = 'PENDING', next_attempt_at = NULL,"
                + " published_at = NULL WHERE event_id = :e")
        .param("e", requested)
        .update();
    await(Duration.ofSeconds(20))
        .until(() ->
            jdbc.sql(
                        "SELECT count(*) FROM job_seeker_profile.outbox WHERE event_id = :e"
                            + " AND status = 'PUBLISHED' AND published_at IS NOT NULL")
                    .param("e", requested)
                    .query(Long.class)
                    .single()
                == 1);
    org.awaitility.Awaitility.await()
        .during(Duration.ofSeconds(1))
        .atMost(Duration.ofSeconds(10))
        .untilAsserted(() -> {
          assertThat(count("SELECT count(*) FROM notification.inbox WHERE event_id = ?", requested))
              .as("deduplicated by the inbox")
              .isOne();
          assertThat(deliveries(seekerId, "ACCOUNT_DELETION_CONFIRMATION")).hasSize(1);
          assertThat(deliveryStatus(seekerId, "ACCOUNT_DELETION_CONFIRMATION", "EMAIL"))
              .isEqualTo("DELIVERED");
        });

    // The saga does not wait for BC-15: six acks, IAM after the grace, still exactly seven
    await(Duration.ofSeconds(20)).until(() -> ackContexts(seekerId).size() == 6);
    assertThat(ackContexts(seekerId)).doesNotContain("IAM");
    clock.advance(Duration.ofMinutes(60));
    awaitDeleted(seekerId);
    assertThat(ackContexts(seekerId)).containsExactlyInAnyOrderElementsOf(SEVEN);

    // #53: the final mail is delivered from the snapshot (IAM no longer has the address)
    UUID completed = single(completedEvents(seekerId));
    await(Duration.ofSeconds(30))
        .untilAsserted(() ->
            assertThat(notificationInbox(completed, OnAccountDeletionCompleted.NAME))
                .isEqualTo("PROCESSED"));
    awaitDelivered(seekerId, "ACCOUNT_DELETION_COMPLETED", "EMAIL");
    assertThat(
            jdbc.sql("SELECT email FROM identity_access.user_account WHERE user_account_id = :u")
                .param("u", seekerId)
                .query(String.class)
                .optional())
        .as("IAM has erased the address")
        .isEmpty();

    // then the snapshot is erased and the delivery log anonymised; the tombstone stays
    await(Duration.ofSeconds(30))
        .untilAsserted(() -> assertThat(snapshot(seekerId).get("erased_at")).isNotNull());
    Map<String, Object> erased = snapshot(seekerId);
    assertThat(erased.get("email")).as("address erased").isNull();
    assertThat(erased.get("completed_at")).isNotNull();
    assertThat(
            rows(
                "SELECT masked_address, params::text AS params FROM notification.delivery"
                    + " WHERE recipient_id = ?",
                seekerId))
        .hasSizeGreaterThanOrEqualTo(2)
        .allSatisfy(d -> {
          assertThat(d.get("masked_address")).isNull();
          assertThat(d.get("params")).isEqualTo("{}");
        });
    assertThat(notificationRows(seekerId)).isZero();
    assertThat(
            count(
                "SELECT count(*) FROM notification.delivery WHERE recipient_id = ?"
                    + " AND notification_type IN ('ACCOUNT_DELETION_CONFIRMATION',"
                    + " 'ACCOUNT_DELETION_COMPLETED') AND status = 'DELIVERED'",
                seekerId))
        .isEqualTo(2);
    assertNoBadNotificationInboxRows();
  }

  @Test
  @DisplayName(
      "T-SYS-109 T-SAGA-AccountDeletion-25 the request-received mail is still PENDING (provider outage) when APP's #8 failure is recovered by the reconciler's re-published #8 at +72 h: BC-15 processes the re-published #8 (new eventId) without a second request-received mail and without skipping the pending mandatory one; once the provider is back the mail is DELIVERED exactly once and the final mail follows #53")
  void republishedRequestDoesNotDropOrDuplicateTheRequestMail() {
    Login seeker = givenMailableSeeker();
    UUID seekerId = seeker.id().value();
    gateway().script(seekerId, Mode.UNAVAILABLE);
    try {
      faults.rejectOnce(PurgeContext.APP, seekerId);
      requestDeletion(seeker, UUID.randomUUID());
      UUID origin = deletionRequests(seekerId).get(0);
      Instant requestedAt = Times.toInstant(process(seekerId).get("requested_at"));
      await(Duration.ofSeconds(30))
          .untilAsserted(() -> {
            Map<String, Object> d = firstDelivery(seekerId, "ACCOUNT_DELETION_CONFIRMATION");
            assertThat(d.get("status")).isEqualTo("PENDING");
            assertThat(((Number) d.get("attempts")).intValue()).isGreaterThanOrEqualTo(1);
          });
      assertThat(notificationInbox(origin, OnAccountDeletionRequested.NAME)).isEqualTo("PROCESSED");
      await(Duration.ofSeconds(20)).until(() -> ackContexts(seekerId).size() == 5);
      clock.advance(Duration.ofMinutes(60));
      await(Duration.ofSeconds(20)).until(() -> ackContexts(seekerId).size() == 6);
      assertThat(ackContexts(seekerId)).doesNotContain("APP");

      // the reconciler stalls the process and re-publishes #8
      clock.set(requestedAt.plus(ACK_TIMEOUT).plus(Duration.ofMinutes(1)));
      await(Duration.ofSeconds(30)).until(() -> deletionRequests(seekerId).size() == 2);
      UUID republished = deletionRequests(seekerId).get(1);
      await(Duration.ofSeconds(30))
          .untilAsserted(() ->
              assertThat(notificationInbox(republished, OnAccountDeletionRequested.NAME))
                  .isEqualTo("PROCESSED"));
      List<Map<String, Object>> request = deliveries(seekerId, "ACCOUNT_DELETION_CONFIRMATION");
      assertThat(request).as("no second request-received mail").hasSize(1);
      assertThat(request.get(0).get("status"))
          .as("the pending mandatory mail is not skipped by the re-published #8")
          .isEqualTo("PENDING");
      assertThat(request.get(0).get("contact_source")).isEqualTo("DELETION_SNAPSHOT");

      // the provider is back: the mail is delivered once, then the saga completes with the final
      // mail
      gateway().clear(seekerId);
      clock.advance(Duration.ofHours(1).plusMinutes(1));
      awaitDelivered(seekerId, "ACCOUNT_DELETION_CONFIRMATION", "EMAIL");
      awaitDeleted(seekerId);
      assertThat(ackContexts(seekerId)).containsExactlyInAnyOrderElementsOf(SEVEN);
      awaitDelivered(seekerId, "ACCOUNT_DELETION_COMPLETED", "EMAIL");
      assertThat(deliveries(seekerId, "ACCOUNT_DELETION_CONFIRMATION")).hasSize(1);
      assertThat(deliveries(seekerId, "ACCOUNT_DELETION_COMPLETED")).hasSize(1);
      await(Duration.ofSeconds(30))
          .untilAsserted(() -> assertThat(snapshot(seekerId).get("erased_at")).isNotNull());
      assertNoBadNotificationInboxRows();
    } finally {
      gateway().clear(seekerId);
    }
  }

  // ---------------------------------------------------------------- helpers

  private Map<String, Object> snapshot(UUID seekerId) {
    return single(
        rows(
            "SELECT email, request_delivery_id, final_delivery_id, completed_at, erased_at"
                + " FROM notification.pending_deletion_confirmation WHERE job_seeker_id = ?",
            seekerId));
  }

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
    await(Duration.ofSeconds(60))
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

  private List<UUID> deletionRequests(UUID seekerId) {
    return jdbc.sql(
            "SELECT event_id FROM job_seeker_profile.outbox"
                + " WHERE event_type = 'AccountDeletionRequested' AND aggregate_id = :s"
                + " ORDER BY position")
        .param("s", seekerId.toString())
        .query(UUID.class)
        .list();
  }

  private List<UUID> completedEvents(UUID seekerId) {
    return jdbc.sql(
            "SELECT event_id FROM job_seeker_profile.outbox"
                + " WHERE event_type = 'AccountDeletionCompleted' AND aggregate_id = :s")
        .param("s", seekerId.toString())
        .query(UUID.class)
        .list();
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

  private static <T> T single(List<T> list) {
    assertThat(list).hasSize(1);
    return list.get(0);
  }
}
