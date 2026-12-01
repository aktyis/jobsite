package org.jobsite.buildingblocks.infrastructure.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** §L P1-REV-POOL connection budget. */
class RoundLimiterTest {

  @Test
  @DisplayName("reserve = max(2, pool/3); rounds = max(1, (pool - reserve)/2)")
  void formula() {
    assertThat(RoundLimiter.forPool(30, null).maxConcurrentRounds()).isEqualTo(10);
    assertThat(RoundLimiter.forPool(10, null).maxConcurrentRounds()).isEqualTo(3);
    assertThat(RoundLimiter.forPool(2, null).maxConcurrentRounds()).isEqualTo(1);
    assertThat(RoundLimiter.reserve(30)).isEqualTo(10);
    assertThat(RoundLimiter.reserve(4)).isEqualTo(2);
  }

  @Test
  @DisplayName("a configured value wins (a too large one only warns); pool must be positive")
  void configured() {
    assertThat(RoundLimiter.forPool(10, 20).maxConcurrentRounds()).isEqualTo(20);
    assertThatThrownBy(() -> RoundLimiter.forPool(0, null))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
