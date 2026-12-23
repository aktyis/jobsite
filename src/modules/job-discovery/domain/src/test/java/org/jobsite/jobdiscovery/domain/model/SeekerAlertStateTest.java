package org.jobsite.jobdiscovery.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.jobdiscovery.domain.Fx.*;

import org.junit.jupiter.api.Test;

class SeekerAlertStateTest {

  @Test
  void u16OlderEventIsIgnoredNewerApplies() {
    SeekerAlertState s = SeekerAlertState.rehydrate(seeker(1), 1L, true, T2);
    assertThat(s.apply(false, T1)).isFalse();
    assertThat(s.suspended()).isTrue();
    assertThat(s.changedAt()).isEqualTo(T2);
    assertThat(s.apply(false, T3)).isTrue();
    assertThat(s.suspended()).isFalse();
    assertThat(s.changedAt()).isEqualTo(T3);
  }

  @Test
  void equalTimestampApplies() {
    SeekerAlertState s = SeekerAlertState.rehydrate(seeker(1), 1L, true, T2);
    assertThat(s.apply(false, T2)).isTrue();
    assertThat(s.suspended()).isFalse();
  }

  @Test
  void sameValueReportsNoChangeButMovesGuard() {
    SeekerAlertState s = SeekerAlertState.initial(seeker(1), T0);
    assertThat(s.suspended()).isFalse();
    assertThat(s.version()).isZero();
    assertThat(s.apply(false, T1)).isFalse();
    assertThat(s.changedAt()).isEqualTo(T1);
    assertThat(s.apply(true, T2)).isTrue();
    assertThat(s.jobSeekerId()).isEqualTo(seeker(1));
  }
}
