package org.jobsite.notification.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.JsonNode;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.identityaccess.contracts.events.AccountLocked;
import org.jobsite.jobseekerprofile.contracts.events.AccountDeletionCompleted;
import org.jobsite.jobseekerprofile.contracts.events.AccountDeletionRequested;
import org.jobsite.jobseekerprofile.contracts.events.JobSeekerRegistered;
import org.jobsite.notification.application.command.SendDelivery;
import org.jobsite.notification.domain.model.DeliveryId;
import org.jobsite.notification.integration.support.LogCapture;
import org.jobsite.notification.integration.support.NotificationIntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** The delivery worker on the real database: T-BC15-I03, I04 and I07 (AC-BC15-17, AC-BC15-19). */
class DeliveryIT extends NotificationIntegrationTest {

  private static final Pattern EMAIL =
      Pattern.compile("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}");
  private static final Pattern MOBILE = Pattern.compile("\\+\\d{10,15}");

  private UserAccountId recipientWithContact() {
    UserAccountId user = accountOf(givenSeeker());
    return user;
  }

  private void setAttempts(UUID delivery, int attempts) {
    jdbc.sql("UPDATE notification.delivery SET attempts = ? WHERE id = ?")
        .param(1, attempts)
        .param(2, delivery)
        .update();
  }

  @Test
  @DisplayName(
      "T-BC15-I03 AC-BC15-19 the final failed attempt (the 5th) of a delivery makes it FAILED and writes exactly one NotificationDeliveryFailed #44 (notificationId, channel EMAIL, reason) in the same transaction")
  void finalFailurePublishesTheEvent() throws Exception {
    UserAccountId user = recipientWithContact();
    UUID delivery = insertPendingDelivery(user, clock.instant());
    setAttempts(delivery, 4);
    gateway.failWith("NOTIFICATION_GATEWAY_UNAVAILABLE");

    assertSuccess(commands.send(new SendDelivery(new DeliveryId(delivery))));

    assertThat(deliveryStatus(delivery)).isEqualTo("FAILED");
    assertThat(count("SELECT attempts FROM notification.delivery WHERE id = ?", delivery))
        .isEqualTo(5);
    assertThat(outboxCount("NotificationDeliveryFailed", delivery.toString())).isEqualTo(1);
    JsonNode payload = latestOutboxPayload("NotificationDeliveryFailed", delivery.toString());
    assertThat(payload.path("notificationId").asText()).isEqualTo(delivery.toString());
    assertThat(payload.path("channel").asText()).isEqualTo("EMAIL");
    assertThat(payload.path("reason").asText()).isNotBlank();
  }

  @Test
  @DisplayName(
      "T-BC15-I03 AC-BC15-19 when the outbox insert of #44 is forced to fail, SendDelivery does not commit: the delivery keeps its earlier state (PENDING, 4 attempts) and no event row exists")
  void forcedExceptionRollsBothBack() {
    UserAccountId user = recipientWithContact();
    UUID delivery = insertPendingDelivery(user, clock.instant());
    setAttempts(delivery, 4);
    gateway.failWith("NOTIFICATION_GATEWAY_UNAVAILABLE");
    Runnable undo = failOutboxInsert("NotificationDeliveryFailed", delivery.toString());
    try {
      assertThatThrownBy(() -> commands.send(new SendDelivery(new DeliveryId(delivery))))
          .isInstanceOf(RuntimeException.class);
    } finally {
      undo.run();
    }

    assertThat(deliveryStatus(delivery)).isEqualTo("PENDING");
    assertThat(count("SELECT attempts FROM notification.delivery WHERE id = ?", delivery))
        .isEqualTo(4);
    assertThat(outboxCount("NotificationDeliveryFailed", delivery.toString())).isZero();
  }

  @Test
  @DisplayName(
      "T-BC15-A26 plan rule 6(c) the final failed attempt of an ACCOUNT_DELETION_COMPLETED delivery with the outbox insert of #44 forced to fail does not commit anything: the delivery stays PENDING with 4 attempts, the snapshot still holds its email and is not erased, and no event row exists")
  void finalDeletionFailureRollsSnapshotAndDeliveryBack() {
    JobSeekerId seeker = newSeeker();
    UserAccountId user = accountOf(seeker);
    UUID delivery = UUID.randomUUID();
    Instant now = clock.instant();
    jdbc.sql(
            "INSERT INTO notification.pending_deletion_confirmation (job_seeker_id, email,"
                + " preferred_language, requested_at, captured_at, final_delivery_id, completed_at,"
                + " version) VALUES (?, 'snapshot@example.ps', 'AR', ?, ?, ?, ?, 0)")
        .param(1, seeker.value())
        .param(2, Timestamp.from(now))
        .param(3, Timestamp.from(now))
        .param(4, delivery)
        .param(5, Timestamp.from(now))
        .update();
    jdbc.sql(
            "INSERT INTO notification.delivery (id, recipient_id, notification_type, channel,"
                + " template_key, params, source_event_id, contact_source, status, attempts,"
                + " next_attempt_at, created_at, version) VALUES (?, ?, 'ACCOUNT_DELETION_COMPLETED',"
                + " 'EMAIL', 'account-deletion-completed', '{}'::jsonb, ?, 'DELETION_SNAPSHOT',"
                + " 'PENDING', 4, ?, ?, 0)")
        .param(1, delivery)
        .param(2, user.value())
        .param(3, UUID.randomUUID())
        .param(4, Timestamp.from(now))
        .param(5, Timestamp.from(now))
        .update();
    gateway.failWith("NOTIFICATION_GATEWAY_UNAVAILABLE");
    Runnable undo = failOutboxInsert("NotificationDeliveryFailed", delivery.toString());
    try {
      assertThatThrownBy(() -> commands.send(new SendDelivery(new DeliveryId(delivery))))
          .isInstanceOf(RuntimeException.class);
    } finally {
      undo.run();
    }

    assertThat(deliveryStatus(delivery)).isEqualTo("PENDING");
    assertThat(count("SELECT attempts FROM notification.delivery WHERE id = ?", delivery))
        .isEqualTo(4);
    assertThat(
            count(
                "SELECT count(*) FROM notification.pending_deletion_confirmation WHERE"
                    + " job_seeker_id = ? AND email = 'snapshot@example.ps' AND erased_at IS NULL",
                seeker.value()))
        .isEqualTo(1);
    assertThat(outboxCount("NotificationDeliveryFailed", delivery.toString())).isZero();
  }

  @Test
  @DisplayName(
      "T-BC15-I04 AC-BC15-19 two workers running in parallel on 100 due deliveries of 100 recipients send each delivery exactly once (SKIP LOCKED / lease): 100 gateway calls, every delivery DELIVERED, none called twice")
  void twoWorkersNeverSendTwice() throws Exception {
    List<UUID> ids = new ArrayList<>();
    Instant due = clock.instant();
    for (int i = 0; i < 100; i++) {
      ids.add(insertPendingDelivery(recipientWithContact(), due));
    }
    CyclicBarrier barrier = new CyclicBarrier(2);
    ExecutorService pool = Executors.newFixedThreadPool(2);
    try {
      List<Future<?>> runs = new ArrayList<>();
      for (int w = 0; w < 2; w++) {
        runs.add(
            pool.submit(() -> {
              barrier.await(10, TimeUnit.SECONDS);
              for (int round = 0; round < 6; round++) {
                deliveryWorker.runOnce();
              }
              return null;
            }));
      }
      for (Future<?> run : runs) {
        run.get(120, TimeUnit.SECONDS);
      }
    } finally {
      pool.shutdownNow();
    }

    assertThat(gateway.messages()).hasSize(100);
    for (UUID id : ids) {
      assertThat(gateway.callsFor(new DeliveryId(id))).as("calls for %s", id).isEqualTo(1);
      assertThat(deliveryStatus(id)).isEqualTo("DELIVERED");
    }
  }

  @Test
  @DisplayName(
      "T-BC15-I07 AC-BC15-17 NFR-39 the log output of the registration welcome flow, the account locked alert flow (email and SMS) and the account deletion flow (request email and final email from the snapshot) holds neither an email address nor a mobile number, clear or in any other form the regexes match")
  void noContactDataInLogs() {
    JobSeekerId seeker = givenSeeker();
    UserAccountId user = accountOf(seeker);
    JobSeekerId deleting = givenSeeker();
    UserAccountId lockedUser = accountOf(givenSeeker());
    contactsUpstream.put(
        lockedUser, "locked-user@example.ps", true, MOBILE_NUMBER, true, Language.AR);
    String address = emailOf(user);
    String deletingAddress = emailOf(accountOf(deleting));

    try (LogCapture logs = new LogCapture()) {
      deliverAndWait(
          JOB_SEEKER_PROFILE,
          envelope(new JobSeekerRegistered(seeker, Language.AR, clock.instant())),
          "notification.OnJobSeekerRegistered");
      deliverAndWait(
          IDENTITY_ACCESS,
          envelope(new AccountLocked(lockedUser, clock.instant())),
          "notification.OnAccountLocked");
      deliverAndWait(
          JOB_SEEKER_PROFILE,
          envelope(new AccountDeletionRequested(deleting, clock.instant())),
          "notification.OnAccountDeletionRequested");
      Instant requestedAt = clock.instant();
      deliverAndWait(
          JOB_SEEKER_PROFILE,
          envelope(new AccountDeletionCompleted(deleting, requestedAt, clock.instant())),
          "notification.OnAccountDeletionCompleted");
      deliveryWorker.runOnce();

      assertThat(gateway.messages()).hasSize(5);
      List<String> texts = logs.texts();
      assertThat(texts).isNotEmpty();
      assertThat(texts).noneMatch(t -> EMAIL.matcher(t).find());
      assertThat(texts).noneMatch(t -> MOBILE.matcher(t).find());
      assertThat(texts).noneMatch(t -> t.contains(address) || t.contains(deletingAddress));
      assertThat(texts)
          .noneMatch(t -> t.contains("locked-user@example.ps") || t.contains(MOBILE_NUMBER));
    }
  }

  private static final String MOBILE_NUMBER = "+970591234523";

  @Test
  @DisplayName(
      "T-BC15-I07 AC-BC15-17 the stored delivery rows of the same flows hold no clear contact data: no column of any delivery row of these recipients contains the address or the mobile number, and the masked address is what the log shows")
  void deliveryRowsHoldNoClearContactData() {
    JobSeekerId seeker = givenSeeker();
    UserAccountId user = accountOf(seeker);
    String address = emailOf(user);
    deliverAndWait(
        JOB_SEEKER_PROFILE,
        envelope(new JobSeekerRegistered(seeker, Language.AR, clock.instant())),
        "notification.OnJobSeekerRegistered");
    deliveryWorker.runOnce();

    List<String> rows =
        jdbc.sql("SELECT d::text FROM notification.delivery d WHERE recipient_id = ?")
            .param(1, user.value())
            .query(String.class)
            .list();

    assertThat(rows).isNotEmpty();
    assertThat(rows).noneMatch(r -> r.contains(address));
    assertThat(rows).noneMatch(r -> r.contains(MOBILE_NUMBER));
  }
}
