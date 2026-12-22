package org.jobsite.jobseekerprofile.domain.model.deletion;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import org.junit.jupiter.api.Test;

/** Code review S2: the timeouts must be ordered, checked at startup. */
class TimeoutPolicyTest {

  private static AccountDeletionTimeoutPolicy policy(
      long ackH, long retryH, long escH, long legalH) {
    return new AccountDeletionTimeoutPolicy(
        Duration.ofHours(ackH),
        Duration.ofHours(retryH),
        Duration.ofHours(escH),
        Duration.ofHours(legalH));
  }

  @Test
  void defaultsAreAccepted() {
    assertThatCode(() -> policy(72, 24, 168, 720)).doesNotThrowAnyException();
  }

  @Test
  void escalationMustComeBeforeTheLegalDeadline() {
    assertThatThrownBy(() -> policy(72, 24, 720, 720))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("legal-deadline");
    assertThatThrownBy(() -> policy(72, 24, 721, 720)).isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void stallMustComeBeforeTheEscalation() {
    assertThatThrownBy(() -> policy(168, 24, 168, 720))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("escalate-after");
  }

  @Test
  void durationsMustBePositive() {
    assertThatThrownBy(() -> policy(0, 24, 168, 720)).isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> policy(72, 0, 168, 720)).isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> policy(-1, 24, 168, 720)).isInstanceOf(IllegalArgumentException.class);
  }
}
