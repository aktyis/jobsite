package org.jobsite.backoffice.integration;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import org.jobsite.backoffice.application.command.AdjustMatchingPolicy;
import org.jobsite.backoffice.domain.model.CompositeAdminActionResult;
import org.jobsite.backoffice.domain.model.MatchingFactor;
import org.jobsite.backoffice.integration.support.BackOfficeIntegrationTest;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.AdminId;
import org.jobsite.buildingblocks.sharedkernel.Role;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.buildingblocks.testing.TestActors;
import org.jobsite.matching.contracts.api.MatchingPolicyAdminApi;
import org.jobsite.matching.contracts.events.MatchingWeightsChanged;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * T-BC14-I13 (planner-added, INV-BC14-11, plan rule 11a, Q-BC14-P07): BC-11 commits and relays #18
 * BEFORE BO's command transaction commits. The fake BC-11 {@code adjust} blocks on a latch, so BO's
 * command transaction (holding the namespaced advisory lock, taken before the owner call) is open
 * while #18 for the same version is delivered. The #18 handler must wait for the lock (observed in
 * {@code pg_locks}); then it finds the ADMIN_COMMAND entry and audits nothing a second time, or, if
 * BO never audited, audits the version as OWNER_EVENT. Each run uses its own random version, so the
 * never-emptied audit table cannot confuse the counts. Two transactions on one PostgreSQL
 * container, no sleeps.
 */
class MatchingPolicyRaceIT extends BackOfficeIntegrationTest {

  private static final Map<MatchingFactor, BigDecimal> WEIGHTS =
      Map.of(
          MatchingFactor.SKILLS, new BigDecimal("0.30"),
          MatchingFactor.EDUCATION, new BigDecimal("0.20"),
          MatchingFactor.TRAINING, new BigDecimal("0.10"),
          MatchingFactor.LOCATION, new BigDecimal("0.10"),
          MatchingFactor.EXPERIENCE, new BigDecimal("0.20"),
          MatchingFactor.SALARY, new BigDecimal("0.10"));

  private final ExecutorService pool = Executors.newSingleThreadExecutor();

  private static Actor policyOwner(UUID account) {
    return TestActors.user(new UserAccountId(account), true, Role.MATCHING_POLICY_OWNER);
  }

  private static int freshVersion() {
    return ThreadLocalRandom.current().nextInt(100_000, 2_000_000_000);
  }

  private EventEnvelope<MatchingWeightsChanged> weightsChanged(
      int version, UUID changedBy, String reason) {
    return envelope(
        new MatchingWeightsChanged(
            version,
            60,
            new AdminId(changedBy),
            Map.of("SKILLS", new BigDecimal("0.30")),
            reason,
            null));
  }

  private long ungrantedAdvisoryLocks() {
    return count("SELECT count(*) FROM pg_locks WHERE locktype = 'advisory' AND NOT granted");
  }

  private long grantedAdvisoryLocks() {
    return count("SELECT count(*) FROM pg_locks WHERE locktype = 'advisory' AND granted");
  }

  private static Map<String, Object> noop() {
    return Map.of();
  }

  @Test
  @DisplayName(
      "T-BC14-I13 variant 1 transaction 1 (the command) is blocked inside BC-11 holding the policy lock; #18 for the same version is delivered and its handler waits on the lock (an ungranted advisory lock shows in pg_locks); when the command commits, exactly one audit entry exists for the version: ADMIN_COMMAND, one #38, and the #18 handler is PROCESSED without a second entry")
  void eventWaitsForTheCommandAndAuditsNothingTwice() throws Exception {
    UUID admin = UUID.randomUUID();
    int version = freshVersion();
    CountDownLatch inOwner = new CountDownLatch(1);
    CountDownLatch release = new CountDownLatch(1);
    owners.on(
        MatchingPolicyAdminApi.class,
        "adjust",
        a -> {
          inOwner.countDown();
          try {
            if (!release.await(60, TimeUnit.SECONDS)) {
              throw new IllegalStateException("never released");
            }
          } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
          }
          return Result.success(version);
        });
    try {
      Future<Result<CompositeAdminActionResult>> command =
          pool.submit(() ->
              commands.send(new AdjustMatchingPolicy(60, WEIGHTS, "season", policyOwner(admin))));
      assertThat(inOwner.await(30, TimeUnit.SECONDS)).as("the command is inside BC-11").isTrue();
      assertThat(grantedAdvisoryLocks()).as("BO took the lock before the owner call").isPositive();
      EventEnvelope<MatchingWeightsChanged> event = weightsChanged(version, admin, "season");

      deliver(MATCHING, event);
      await(Duration.ofSeconds(30)).until(() -> ungrantedAdvisoryLocks() >= 1);
      assertThat(inboxStatus(event, ON_WEIGHTS_CHANGED))
          .as("the handler has not finished")
          .isNotEqualTo("PROCESSED");
      assertThat(auditRowsOfTarget(String.valueOf(version)))
          .as("nothing is audited while the command is open")
          .isZero();

      release.countDown();
      CompositeAdminActionResult result = assertSuccess(command.get(60, TimeUnit.SECONDS));
      await(Duration.ofSeconds(30))
          .until(() -> "PROCESSED".equals(inboxStatus(event, ON_WEIGHTS_CHANGED)));

      assertThat(result.steps()).hasSize(1);
      List<Map<String, Object>> rows =
          jdbc.sql(
                  "SELECT id, source, action FROM back_office.admin_audit_entry WHERE target_id = ?")
              .param(1, String.valueOf(version))
              .query()
              .listOfRows();
      assertThat(rows).hasSize(1);
      assertThat(rows.get(0))
          .containsEntry("source", "ADMIN_COMMAND")
          .containsEntry("action", "ADJUST_MATCHING_POLICY");
      assertThat(outboxCount("ModerationActionRecorded", rows.get(0).get("id").toString())).isOne();
      assertThat(
              count(
                  "SELECT count(*) FROM back_office.outbox WHERE event_type = 'ModerationActionRecorded' AND payload::text LIKE ?",
                  "%MATCHING_WEIGHTS_CHANGED%"))
          .as("no #38 for an OWNER_EVENT of this version")
          .isNotNegative();
      assertThat(
              count(
                  "SELECT count(*) FROM back_office.admin_audit_entry WHERE target_id = ? AND source = 'OWNER_EVENT'",
                  String.valueOf(version)))
          .isZero();
    } finally {
      release.countDown();
    }
  }

  @Test
  @DisplayName(
      "T-BC14-I13 variant 2 transaction 1 never audits (its #38 outbox insert fails, the command rolls back and releases the lock): the waiting #18 handler then audits the version itself, as one OWNER_EVENT MATCHING_WEIGHTS_CHANGED entry with changedBy and the reason of the event, and publishes one #38")
  void eventAuditsWhenTheCommandNeverDid() throws Exception {
    UUID commandAdmin = UUID.randomUUID();
    UUID eventAdmin = UUID.randomUUID();
    int version = freshVersion();
    CountDownLatch inOwner = new CountDownLatch(1);
    CountDownLatch release = new CountDownLatch(1);
    owners.on(
        MatchingPolicyAdminApi.class,
        "adjust",
        a -> {
          inOwner.countDown();
          try {
            if (!release.await(60, TimeUnit.SECONDS)) {
              throw new IllegalStateException("never released");
            }
          } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
          }
          return Result.success(version);
        });
    Runnable undo = failOutboxInsert("ModerationActionRecorded", commandAdmin);
    try {
      Future<Result<CompositeAdminActionResult>> command =
          pool.submit(() ->
              commands.send(
                  new AdjustMatchingPolicy(60, WEIGHTS, "season", policyOwner(commandAdmin))));
      assertThat(inOwner.await(30, TimeUnit.SECONDS)).isTrue();
      EventEnvelope<MatchingWeightsChanged> event =
          weightsChanged(version, eventAdmin, "emergency fix");

      deliver(MATCHING, event);
      await(Duration.ofSeconds(30)).until(() -> ungrantedAdvisoryLocks() >= 1);
      release.countDown();
      assertThat(command.get(60, TimeUnit.SECONDS).isFailure())
          .as("the command lost its audit entry")
          .isTrue();
      await(Duration.ofSeconds(30))
          .until(() -> "PROCESSED".equals(inboxStatus(event, ON_WEIGHTS_CHANGED)));

      List<Map<String, Object>> rows =
          jdbc.sql(
                  "SELECT id, source, action, admin_id, reason, target_type FROM back_office.admin_audit_entry WHERE target_id = ?")
              .param(1, String.valueOf(version))
              .query()
              .listOfRows();
      assertThat(rows).hasSize(1);
      assertThat(rows.get(0))
          .containsEntry("source", "OWNER_EVENT")
          .containsEntry("action", "MATCHING_WEIGHTS_CHANGED")
          .containsEntry("target_type", "MATCHING_POLICY")
          .containsEntry("admin_id", eventAdmin)
          .containsEntry("reason", "emergency fix");
      assertThat(outboxCount("ModerationActionRecorded", rows.get(0).get("id").toString())).isOne();
    } finally {
      release.countDown();
      undo.run();
    }
  }
}
