package org.jobsite.buildingblocks.infrastructure.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Foundations §6.3 item 7 retry schedule and messaging defaults. */
class BackoffTest {

  @Test
  @DisplayName("1 s, 5 s, 30 s, 2 min, 10 min, then 10 min")
  void schedule() {
    assertThat(Backoff.after(1)).isEqualTo(Duration.ofSeconds(1));
    assertThat(Backoff.after(2)).isEqualTo(Duration.ofSeconds(5));
    assertThat(Backoff.after(3)).isEqualTo(Duration.ofSeconds(30));
    assertThat(Backoff.after(4)).isEqualTo(Duration.ofMinutes(2));
    assertThat(Backoff.after(5)).isEqualTo(Duration.ofMinutes(10));
    assertThat(Backoff.after(42)).isEqualTo(Duration.ofMinutes(10));
    assertThatThrownBy(() -> Backoff.after(0)).isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("messaging defaults: 200 ms polling, 10 attempts, batch 100")
  void defaults() {
    MessagingProperties p = MessagingProperties.defaults();
    assertThat(p.relayPollInterval()).isEqualTo(Duration.ofMillis(200));
    assertThat(p.inboxPollInterval()).isEqualTo(Duration.ofMillis(200));
    assertThat(p.maxAttempts()).isEqualTo(10);
    assertThat(p.batchSize()).isEqualTo(100);
    assertThatThrownBy(() -> new MessagingProperties(Duration.ZERO, null, null, null, null))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new MessagingProperties(null, null, 0, null, null))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
