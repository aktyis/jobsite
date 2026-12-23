package org.jobsite.jobseekerprofile.domain.model.deletion;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.junit.jupiter.api.Test;

class AccountDeletionTest {

  private static final Instant T0 = Instant.parse("2026-03-01T10:00:00Z");
  private static final AccountDeletionTimeoutPolicy POLICY =
      new AccountDeletionTimeoutPolicy(
          Duration.ofHours(72), Duration.ofHours(24), Duration.ofDays(7), Duration.ofDays(30));

  private static AccountDeletion started() {
    return AccountDeletion.start(
        new JobSeekerId(UUID.randomUUID()), T0, POLICY, UUID.randomUUID(), UUID.randomUUID());
  }

  @Test
  void seventhDistinctAckCompletesExactlyOnce() {
    AccountDeletion d = started();
    DeletionContext[] all = DeletionContext.values();
    for (int i = 0; i < all.length - 1; i++) {
      assertThat(d.acknowledge(all[i], T0, UUID.randomUUID(), T0)).isEqualTo(AckOutcome.RECORDED);
    }
    assertThat(d.acknowledge(all[0], T0, UUID.randomUUID(), T0)).isEqualTo(AckOutcome.IGNORED);
    assertThat(d.acknowledge(all[all.length - 1], T0, UUID.randomUUID(), T0))
        .isEqualTo(AckOutcome.COMPLETED);
    assertThat(d.state()).isEqualTo(AccountDeletionState.COMPLETED);
    assertThat(d.acknowledge(all[all.length - 1], T0, UUID.randomUUID(), T0))
        .isEqualTo(AckOutcome.IGNORED);
    assertThat(d.missingContexts()).isEmpty();
  }

  @Test
  void stallsOnlyAtTheDeadline() {
    AccountDeletion d = started();
    assertThat(d.stallIfOverdue(T0.plus(Duration.ofDays(3)).minusMillis(1))).isFalse();
    assertThat(d.stallIfOverdue(T0.plus(Duration.ofDays(3)))).isTrue();
    assertThat(d.state()).isEqualTo(AccountDeletionState.STALLED);
    assertThat(d.stallIfOverdue(T0.plus(Duration.ofHours(80)))).isFalse();
  }

  @Test
  void acksInAnyOrderCompleteAtTheSeventhDistinctContext() {
    AccountDeletion d = started();
    DeletionContext[] all = DeletionContext.values();
    for (int i = all.length - 1; i > 0; i--) {
      d.acknowledge(all[i], T0, UUID.randomUUID(), T0);
      d.acknowledge(all[i], T0, UUID.randomUUID(), T0);
    }
    assertThat(d.state()).isEqualTo(AccountDeletionState.IN_PROGRESS);
    assertThat(d.missingContexts()).containsExactly(all[0]);
    assertThat(d.acknowledge(all[0], T0, UUID.randomUUID(), T0.plusSeconds(5)))
        .isEqualTo(AckOutcome.COMPLETED);
    assertThat(d.completedAt()).isEqualTo(T0.plusSeconds(5));
    assertThat(d.acks()).hasSize(all.length);
  }

  @Test
  void escalatesOnceAfterSevenDaysWellBeforeTheLegalDeadline() {
    AccountDeletion d = started();
    Instant escalation = T0.plus(Duration.ofDays(7));
    assertThat(d.escalateIfDue(escalation.minusMillis(1), POLICY)).isFalse();
    assertThat(d.escalateIfDue(escalation, POLICY)).isTrue();
    assertThat(d.escalatedAt()).isEqualTo(escalation);
    assertThat(d.escalateIfDue(escalation.plus(Duration.ofDays(1)), POLICY)).isFalse();
    assertThat(d.legalDeadlineAt(POLICY)).isEqualTo(T0.plus(Duration.ofDays(30)));
    assertThat(d.escalatedAt()).isBefore(d.legalDeadlineAt(POLICY));
  }

  @Test
  void retriesOnlyWhileStalledAndEveryRetryInterval() {
    AccountDeletion d = started();
    Instant deadline = T0.plus(Duration.ofDays(3));
    assertThat(d.retryDue(deadline, POLICY)).isFalse();
    d.stallIfOverdue(deadline);
    assertThat(d.retryDue(deadline, POLICY)).isTrue();
    d.recordRetry(deadline);
    assertThat(d.retryCount()).isEqualTo(1);
    assertThat(d.retryDue(deadline.plus(Duration.ofDays(1)).minusMillis(1), POLICY)).isFalse();
    assertThat(d.retryDue(deadline.plus(Duration.ofDays(1)), POLICY)).isTrue();
  }

  @Test
  void completedProcessNeverStallsOrEscalates() {
    AccountDeletion d = started();
    for (DeletionContext c : DeletionContext.values()) {
      d.acknowledge(c, T0, UUID.randomUUID(), T0);
    }
    Instant late = T0.plus(Duration.ofDays(40));
    assertThat(d.stallIfOverdue(late)).isFalse();
    assertThat(d.escalateIfDue(late, POLICY)).isFalse();
    assertThat(d.retryDue(late, POLICY)).isFalse();
    assertThat(d.state()).isEqualTo(AccountDeletionState.COMPLETED);
  }

  @Test
  void startedProcessKeepsItsOrigin() {
    UUID event = UUID.randomUUID();
    UUID correlation = UUID.randomUUID();
    AccountDeletion d =
        AccountDeletion.start(new JobSeekerId(UUID.randomUUID()), T0, POLICY, event, correlation);
    assertThat(d.state()).isEqualTo(AccountDeletionState.STARTED);
    assertThat(d.deadlineAt()).isEqualTo(T0.plus(Duration.ofDays(3)));
    assertThat(d.originEventId()).isEqualTo(event);
    assertThat(d.originCorrelationId()).isEqualTo(correlation);
    assertThat(d.acknowledgedContexts()).isEmpty();
  }

  @Test
  void restoredProcessKeepsItsAcks() {
    JobSeekerId id = new JobSeekerId(UUID.randomUUID());
    java.util.List<PurgeAck> acks =
        java.util.List.of(
            new PurgeAck(DeletionContext.CVA, T0, UUID.randomUUID(), T0),
            new PurgeAck(DeletionContext.MR, T0, UUID.randomUUID(), T0),
            new PurgeAck(DeletionContext.IAM, T0, UUID.randomUUID(), T0));
    AccountDeletion d =
        AccountDeletion.restore(
            id,
            4,
            AccountDeletionState.IN_PROGRESS,
            T0,
            T0.plus(Duration.ofDays(3)),
            UUID.randomUUID(),
            UUID.randomUUID(),
            acks,
            0,
            null,
            null,
            null);

    assertThat(d).isNotNull();
    assertThat(d.version()).isEqualTo(4);
    assertThat(d.acknowledgedContexts())
        .containsExactly(DeletionContext.CVA, DeletionContext.MR, DeletionContext.IAM);
    assertThat(d.missingContexts())
        .containsExactly(
            DeletionContext.JD, DeletionContext.ACT, DeletionContext.APP, DeletionContext.DLS);
    assertThat(d.acknowledge(DeletionContext.MR, T0, UUID.randomUUID(), T0))
        .isEqualTo(AckOutcome.IGNORED);
    for (DeletionContext c :
        java.util.List.of(DeletionContext.JD, DeletionContext.ACT, DeletionContext.APP)) {
      assertThat(d.acknowledge(c, T0, UUID.randomUUID(), T0)).isEqualTo(AckOutcome.RECORDED);
    }
    assertThat(d.acknowledge(DeletionContext.DLS, T0, UUID.randomUUID(), T0))
        .isEqualTo(AckOutcome.COMPLETED);
  }
}
