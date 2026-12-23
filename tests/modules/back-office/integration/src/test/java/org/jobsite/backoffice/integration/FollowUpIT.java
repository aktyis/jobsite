package org.jobsite.backoffice.integration;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.jobsite.backoffice.integration.support.BackOfficeIntegrationTest;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.identityaccess.contracts.api.IdentityAdministration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * The follow-up retrier on PostgreSQL (Q-SAGA-03, INV-BC14-14, plan rule 11b): T-BC14-I12 (two
 * instances, SKIP LOCKED, each follow-up attempted once) and the cadence and give-up values taken
 * from the module's property defaults (PT5M, PT24H) through the real wiring. The retrier bean is
 * driven directly ({@code follow-up.enabled=false}); two threads calling {@code run()} at the same
 * time are two instances as far as the database is concerned.
 */
class FollowUpIT extends BackOfficeIntegrationTest {

  private UUID insertFollowUp(UUID target, Instant createdAt, Instant nextAttemptAt) {
    UUID id = UUID.randomUUID();
    jdbc.sql(
            "INSERT INTO back_office.admin_follow_up (id, correlation_id, action,"
                + " target_user_account_id, reason_code, admin_id, status, attempts, next_attempt_at,"
                + " created_at, updated_at) VALUES (?, ?, 'DISABLE_USER_ACCOUNT', ?, 'BANNED', ?,"
                + " 'PENDING', 0, ?, ?, ?)")
        .param(1, id)
        .param(2, UUID.randomUUID())
        .param(3, target)
        .param(4, UUID.randomUUID())
        .param(5, Timestamp.from(nextAttemptAt))
        .param(6, Timestamp.from(createdAt))
        .param(7, Timestamp.from(createdAt))
        .update();
    return id;
  }

  private Map<String, Object> followUp(UUID id) {
    return row(
        "SELECT status, attempts, next_attempt_at, last_error FROM back_office.admin_follow_up WHERE id = ?",
        id);
  }

  @Test
  @DisplayName(
      "T-BC14-I12 INV-BC14-14 two retrier instances run at the same time over 3 due follow-ups; instance 1 is inside the IAM call of its first row: instance 2 skips that locked row (FOR UPDATE SKIP LOCKED) and handles the other two; after instance 1 is released all three are DONE and every target was disabled exactly once")
  void twoInstancesAttemptEachFollowUpOnce() throws Exception {
    Instant due = clock.instant().minus(Duration.ofMinutes(1));
    List<UUID> targets = List.of(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID());
    List<UUID> ids = targets.stream().map(t -> insertFollowUp(t, due, due)).toList();
    Map<UUID, AtomicInteger> attempts = new ConcurrentHashMap<>();
    CountDownLatch firstEntered = new CountDownLatch(1);
    CountDownLatch release = new CountDownLatch(1);
    AtomicInteger entered = new AtomicInteger();
    owners.on(
        IdentityAdministration.class,
        "disableUserAccount",
        a -> {
          attempts
              .computeIfAbsent(
                  ((org.jobsite.buildingblocks.sharedkernel.UserAccountId) a[0]).value(),
                  k -> new AtomicInteger())
              .incrementAndGet();
          if (entered.incrementAndGet() == 1) {
            firstEntered.countDown();
            try {
              if (!release.await(60, TimeUnit.SECONDS)) {
                throw new IllegalStateException("never released");
              }
            } catch (InterruptedException e) {
              Thread.currentThread().interrupt();
              throw new IllegalStateException(e);
            }
          }
          return Result.success();
        });
    ExecutorService pool = Executors.newFixedThreadPool(2);
    try {
      Future<?> first = pool.submit(retrier::run);
      assertThat(firstEntered.await(30, TimeUnit.SECONDS))
          .as("instance 1 is inside its first row")
          .isTrue();

      Future<?> second = pool.submit(retrier::run);
      second.get(60, TimeUnit.SECONDS);

      long done = ids.stream().filter(id -> "DONE".equals(followUp(id).get("status"))).count();
      assertThat(done).as("instance 2 finished the two rows instance 1 does not hold").isEqualTo(2);
      assertThat(ids.stream().filter(id -> "PENDING".equals(followUp(id).get("status"))))
          .as("the locked row waits for instance 1")
          .hasSize(1);
      release.countDown();
      first.get(60, TimeUnit.SECONDS);
    } finally {
      release.countDown();
      pool.shutdownNow();
    }

    assertThat(ids).allSatisfy(id -> assertThat(followUp(id)).containsEntry("status", "DONE"));
    assertThat(attempts.keySet()).containsExactlyInAnyOrderElementsOf(targets);
    assertThat(attempts.values()).allSatisfy(n -> assertThat(n.get()).isOne());
    assertThat(owners.calls(IdentityAdministration.class, "disableUserAccount")).hasSize(3);
  }

  @Test
  @DisplayName(
      "T-BC14-A40 AC-BC14-30 with the default properties a failing retry reschedules the follow-up 5 minutes ahead (attempts 1, only the error code kept) and one that is 24 hours old is GAVE_UP; a follow-up not yet due is not touched")
  void cadenceAndGiveUpFromTheDefaults() {
    Instant now = clock.instant();
    UUID retryTarget = UUID.randomUUID();
    UUID oldTarget = UUID.randomUUID();
    UUID futureTarget = UUID.randomUUID();
    UUID retry =
        insertFollowUp(
            retryTarget, now.minus(Duration.ofMinutes(6)), now.minus(Duration.ofMinutes(1)));
    UUID old =
        insertFollowUp(
            oldTarget, now.minus(Duration.ofHours(24)), now.minus(Duration.ofMinutes(1)));
    UUID future =
        insertFollowUp(
            futureTarget, now.minus(Duration.ofMinutes(2)), now.plus(Duration.ofMinutes(3)));
    owners.on(
        IdentityAdministration.class,
        "disableUserAccount",
        a ->
            Result.failure(Error.unavailable("IDENTITY_ACCESS_PROVIDER_UNAVAILABLE", "IAM down.")));

    retrier.run();

    Map<String, Object> rescheduled = followUp(retry);
    assertThat(rescheduled.get("status")).isEqualTo("PENDING");
    assertThat(((Number) rescheduled.get("attempts")).intValue()).isOne();
    assertThat(((Timestamp) rescheduled.get("next_attempt_at")).toInstant())
        .isEqualTo(now.plus(Duration.ofMinutes(5)));
    assertThat(rescheduled.get("last_error")).isEqualTo("IDENTITY_ACCESS_PROVIDER_UNAVAILABLE");
    assertThat(followUp(old).get("status")).isEqualTo("GAVE_UP");
    assertThat(followUp(future)).containsEntry("status", "PENDING");
    assertThat(((Number) followUp(future).get("attempts")).intValue()).isZero();
    assertThat(owners.calls(IdentityAdministration.class, "disableUserAccount"))
        .extracting(c -> c.args().get(0))
        .doesNotContain(new org.jobsite.buildingblocks.sharedkernel.UserAccountId(futureTarget));
  }

  @Test
  @DisplayName(
      "T-BC14-A40 a DONE retry is audited once with the stored admin, the stored correlation id and the action DISABLE_USER_ACCOUNT, and published as #38; running the retrier again does not repeat it")
  void successfulRetryIsAuditedOnce() {
    Instant now = clock.instant();
    UUID target = UUID.randomUUID();
    UUID id =
        insertFollowUp(target, now.minus(Duration.ofMinutes(6)), now.minus(Duration.ofMinutes(1)));
    Map<String, Object> stored =
        row("SELECT correlation_id, admin_id FROM back_office.admin_follow_up WHERE id = ?", id);

    retrier.run();
    retrier.run();

    assertThat(followUp(id)).containsEntry("status", "DONE");
    List<Map<String, Object>> rows =
        jdbc.sql(
                "SELECT id, outcome, admin_id, correlation_id, action FROM back_office.admin_audit_entry WHERE target_id = ?")
            .param(1, target.toString())
            .query()
            .listOfRows();
    assertThat(rows).hasSize(1);
    assertThat(rows.get(0))
        .containsEntry("outcome", "ACCEPTED")
        .containsEntry("action", "DISABLE_USER_ACCOUNT")
        .containsEntry("admin_id", stored.get("admin_id"))
        .containsEntry("correlation_id", stored.get("correlation_id"));
    assertThat(outboxCount("ModerationActionRecorded", rows.get(0).get("id").toString())).isOne();
    assertThat(owners.calls(IdentityAdministration.class, "disableUserAccount")).hasSize(1);
  }
}
