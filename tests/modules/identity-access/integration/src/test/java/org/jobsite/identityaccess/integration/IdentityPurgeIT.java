package org.jobsite.identityaccess.integration;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.awaitility.Awaitility;
import org.jobsite.backoffice.contracts.events.SystemSettingChanged;
import org.jobsite.buildingblocks.application.ModuleId;
import org.jobsite.buildingblocks.application.messaging.MessageTransport;
import org.jobsite.buildingblocks.application.messaging.OutboxRecord;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.buildingblocks.contracts.IntegrationEventType;
import org.jobsite.buildingblocks.contracts.IntegrationEvents;
import org.jobsite.buildingblocks.sharedkernel.AdminId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.testing.TestActors;
import org.jobsite.identityaccess.infrastructure.scheduling.IdentityPurgeScheduler;
import org.jobsite.identityaccess.integration.support.IdentityAccessIntegrationTest;
import org.jobsite.jobseekerprofile.contracts.events.AccountDeletionRequested;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * Slice S8 / S9 — #8 and #39 delivered through the kernel transport into the IAM inbox (slice plan
 * §1 level I: {@code MessageTransport.deliver} from the source module, real {@code InboxProcessor})
 * and the purge scheduler (T-BC01-I05, I13; AC-30, 39, 40; Q-BC01-P02).
 */
class IdentityPurgeIT extends IdentityAccessIntegrationTest {

  private static final ModuleId JOB_SEEKER_PROFILE = new ModuleId("job-seeker-profile");
  private static final ModuleId BACK_OFFICE = new ModuleId("back-office");
  private static final String DELETION_HANDLER =
      "identity-access.AccountDeletionRequestedSubscriber";
  private static final String SETTING_HANDLER = "identity-access.SystemSettingChangedSubscriber";

  @Autowired MessageTransport transport;
  @Autowired IdentityPurgeScheduler scheduler;

  private long sourcePosition = System.nanoTime() & 0xFFFFFFFL;

  private <E extends IntegrationEvent> EventEnvelope<E> envelope(E event) {
    IntegrationEventType type = IntegrationEvents.typeOf(event.getClass());
    return new EventEnvelope<>(
        UUID.randomUUID(),
        type.name(),
        type.version(),
        clock.instant(),
        type.aggregateType(),
        event.aggregateId(),
        UUID.randomUUID(),
        null,
        event);
  }

  private void deliver(ModuleId source, EventEnvelope<?> envelope) {
    transport.deliver(source, new OutboxRecord(++sourcePosition, envelope, 0));
  }

  private String inboxStatus(UUID eventId, String handler) {
    List<String> statuses =
        jdbc.sql(
                "SELECT status FROM identity_access.inbox WHERE event_id = :e AND handler_name = :h")
            .param("e", eventId)
            .param("h", handler)
            .query(String.class)
            .list();
    return statuses.isEmpty() ? null : statuses.get(0);
  }

  private EventEnvelope<AccountDeletionRequested> deletionRequested(Login login) {
    return envelope(
        new AccountDeletionRequested(JobSeekerId.forUserAccount(login.id()), clock.instant()));
  }

  private List<Map<String, Object>> acksFor(long highWater, Login login) {
    String id = login.id().value().toString();
    return outboxSince(highWater, "SeekerDataPurged").stream()
        .filter(r -> id.equals(r.get("aggregate_id")))
        .toList();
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

  @Test
  @DisplayName(
      "T-BC01-I05 AC-BC01-30 AC-BC01-39 #8 delivered twice with the same eventId → one PURGE_PENDING transition (one inbox row); after +60 min the scheduler writes exactly one SeekerDataPurged outbox row (aggregateType JobSeeker, causationId = #8 eventId, correlationId = #8 correlationId)")
  void deletionRequestedTwiceThenPurged() {
    Login login = givenActiveSeeker();
    long highWater = outboxHighWater();
    EventEnvelope<AccountDeletionRequested> e1 = deletionRequested(login);
    Instant receivedAt = clock.instant();

    deliver(JOB_SEEKER_PROFILE, e1);
    deliver(JOB_SEEKER_PROFILE, e1);

    await(Duration.ofSeconds(15))
        .until(() -> "PROCESSED".equals(inboxStatus(e1.eventId(), DELETION_HANDLER)));
    assertThat(count("SELECT count(*) FROM identity_access.inbox WHERE event_id = ?", e1.eventId()))
        .isOne();
    Map<String, Object> account =
        jdbc.sql(
                "SELECT status, email, mobile, purge_due_at, purge_causation_event_id"
                    + " FROM identity_access.user_account WHERE user_account_id = :id")
            .param("id", login.id().value())
            .query()
            .singleRow();
    assertThat(account.get("status")).isEqualTo("PURGE_PENDING");
    assertThat(account.get("email")).isEqualTo(login.email());
    assertThat(account.get("purge_causation_event_id")).isEqualTo(e1.eventId());
    assertThat(toInstant(account.get("purge_due_at")))
        .isEqualTo(receivedAt.plus(Duration.ofMinutes(60)));
    assertThat(
            count(
                "SELECT count(*) FROM identity_access.access_log_entry WHERE user_account_id = ?"
                    + " AND event_type = 'ACCOUNT_PURGE_STARTED'",
                login.id().value()))
        .isOne();
    assertThat(acksFor(highWater, login)).isEmpty();

    clock.advance(Duration.ofMinutes(60));
    scheduler.run();

    // a background @Scheduled run may hold the row (SKIP LOCKED): wait for its commit
    await(Duration.ofSeconds(15))
        .untilAsserted(() -> {
          assertThat(status(login.id())).isEqualTo("PURGED");
          assertThat(acksFor(highWater, login)).hasSize(1);
        });
    assertThat(
            jdbc.sql(
                    "SELECT email, mobile FROM identity_access.user_account WHERE user_account_id = :id")
                .param("id", login.id().value())
                .query()
                .singleRow())
        .containsEntry("email", null)
        .containsEntry("mobile", null);
    assertThat(acksFor(highWater, login))
        .singleElement()
        .satisfies(r -> {
          assertThat(r.get("aggregate_type")).isEqualTo("JobSeeker");
          assertThat(r.get("causation_id")).isEqualTo(e1.eventId());
          assertThat(r.get("correlation_id")).isEqualTo(e1.correlationId());
          assertThat((String) r.get("payload"))
              .contains("IAM")
              .doesNotContain(login.email(), login.mobile());
        });
    assertThat(contactLookup.findContact(login.id())).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC01-I13 AC-BC01-30 two scheduler instances running concurrently over 3 due accounts purge each once (FOR UPDATE SKIP LOCKED): 3 ack rows")
  void concurrentSchedulers() throws Exception {
    long highWater = outboxHighWater();
    List<Login> seekers = List.of(givenActiveSeeker(), givenActiveSeeker(), givenActiveSeeker());
    List<EventEnvelope<AccountDeletionRequested>> envelopes = new ArrayList<>();
    for (Login seeker : seekers) {
      EventEnvelope<AccountDeletionRequested> e = deletionRequested(seeker);
      envelopes.add(e);
      deliver(JOB_SEEKER_PROFILE, e);
    }
    await(Duration.ofSeconds(15))
        .until(() ->
            envelopes.stream()
                .allMatch(e -> "PROCESSED".equals(inboxStatus(e.eventId(), DELETION_HANDLER))));
    clock.advance(Duration.ofMinutes(61));

    CyclicBarrier start = new CyclicBarrier(2);
    ExecutorService pool = Executors.newFixedThreadPool(2);
    try {
      List<Future<?>> runs = new ArrayList<>();
      for (int i = 0; i < 2; i++) {
        runs.add(
            pool.submit(() -> {
              start.await(10, TimeUnit.SECONDS);
              scheduler.run();
              return null;
            }));
      }
      for (Future<?> run : runs) {
        run.get(60, TimeUnit.SECONDS);
      }
    } finally {
      pool.shutdownNow();
    }

    await(Duration.ofSeconds(15))
        .untilAsserted(() -> {
          for (Login seeker : seekers) {
            assertThat(status(seeker.id())).isEqualTo("PURGED");
            assertThat(acksFor(highWater, seeker)).hasSize(1);
          }
        });
  }

  @Test
  @DisplayName(
      "AC-BC01-39 #8 for an already PURGED seeker (new eventId) is processed and re-publishes exactly one ack")
  void deletionRequestedAfterPurge() {
    Login login = givenActiveSeeker();
    EventEnvelope<AccountDeletionRequested> e1 = deletionRequested(login);
    deliver(JOB_SEEKER_PROFILE, e1);
    await(Duration.ofSeconds(15))
        .until(() -> "PROCESSED".equals(inboxStatus(e1.eventId(), DELETION_HANDLER)));
    clock.advance(Duration.ofMinutes(60));
    scheduler.run();
    await(Duration.ofSeconds(15)).until(() -> "PURGED".equals(status(login.id())));
    long highWater = outboxHighWater();

    EventEnvelope<AccountDeletionRequested> e2 = deletionRequested(login);
    deliver(JOB_SEEKER_PROFILE, e2);

    await(Duration.ofSeconds(15))
        .until(() -> "PROCESSED".equals(inboxStatus(e2.eventId(), DELETION_HANDLER)));
    assertThat(acksFor(highWater, login))
        .singleElement()
        .satisfies(r -> assertThat(r.get("aggregate_type")).isEqualTo("JobSeeker"));
  }

  @Test
  @DisplayName(
      "AC-BC01-40 #39 for an identity-access.* key updates security_setting with the source eventId; an invalid value is PROCESSED and keeps the previous value; a duplicate delivery has one effect")
  void systemSettingChanged() {
    String key = "identity-access.session-warning-seconds";
    AdminId admin = AdminId.forUserAccount(TestActors.ADMIN_ACCOUNT);
    EventEnvelope<SystemSettingChanged> valid =
        envelope(new SystemSettingChanged(key, "90", admin));
    try {
      deliver(BACK_OFFICE, valid);
      deliver(BACK_OFFICE, valid);
      await(Duration.ofSeconds(15))
          .until(() -> "PROCESSED".equals(inboxStatus(valid.eventId(), SETTING_HANDLER)));
      Map<String, Object> row =
          jdbc.sql(
                  "SELECT setting_value, source_event_id FROM identity_access.security_setting WHERE setting_key = :k")
              .param("k", key)
              .query()
              .singleRow();
      assertThat(row.get("setting_value")).isEqualTo("90");
      assertThat(row.get("source_event_id")).isEqualTo(valid.eventId());
      assertThat(
              count(
                  "SELECT count(*) FROM identity_access.inbox WHERE event_id = ?", valid.eventId()))
          .isOne();

      EventEnvelope<SystemSettingChanged> invalid =
          envelope(new SystemSettingChanged(key, "abc", admin));
      deliver(BACK_OFFICE, invalid);
      await(Duration.ofSeconds(15))
          .until(() -> "PROCESSED".equals(inboxStatus(invalid.eventId(), SETTING_HANDLER)));
      assertThat(
              jdbc.sql(
                      "SELECT setting_value FROM identity_access.security_setting WHERE setting_key = :k")
                  .param("k", key)
                  .query(String.class)
                  .single())
          .isEqualTo("90");

      EventEnvelope<SystemSettingChanged> foreign =
          envelope(
              new SystemSettingChanged("cv-job-analysis.low-confidence-threshold", "60", admin));
      deliver(BACK_OFFICE, foreign);
      Awaitility.await()
          .atMost(Duration.ofSeconds(15))
          .until(() -> {
            String s = inboxStatus(foreign.eventId(), SETTING_HANDLER);
            return s == null || "PROCESSED".equals(s);
          });
      assertThat(
              count(
                  "SELECT count(*) FROM identity_access.security_setting WHERE setting_key = ?",
                  "cv-job-analysis.low-confidence-threshold"))
          .isZero();
    } finally {
      EventEnvelope<SystemSettingChanged> restore =
          envelope(new SystemSettingChanged(key, "120", admin));
      deliver(BACK_OFFICE, restore);
      await(Duration.ofSeconds(15))
          .until(() -> "PROCESSED".equals(inboxStatus(restore.eventId(), SETTING_HANDLER)));
    }
  }
}
