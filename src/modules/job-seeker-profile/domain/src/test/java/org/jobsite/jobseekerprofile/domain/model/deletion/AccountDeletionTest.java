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
}
