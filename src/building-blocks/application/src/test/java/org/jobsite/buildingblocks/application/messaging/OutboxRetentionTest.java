package org.jobsite.buildingblocks.application.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** P3-OUTBOX-PII (a): only PUBLISHED outbox rows older than the retention period are deleted. */
class OutboxRetentionTest {

  private static final Instant NOW = Instant.parse("2026-12-22T10:00:00Z");

  @Test
  @DisplayName("default retention is 14 days; period and cutoff follow the days")
  void defaults() {
    OutboxRetention r = OutboxRetention.defaults();
    assertThat(r.days()).isEqualTo(14).isEqualTo(OutboxRetention.DEFAULT_DAYS);
    assertThat(r.period()).isEqualTo(Duration.ofDays(14));
    assertThat(r.cutoff(NOW)).isEqualTo(Instant.parse("2026-12-08T10:00:00Z"));
    assertThat(new OutboxRetention(1).cutoff(NOW)).isEqualTo(Instant.parse("2026-12-21T10:00:00Z"));
  }

  @Test
  @DisplayName("days below 1 are rejected; 1 is accepted; null now is rejected")
  void validation() {
    assertThatThrownBy(() -> new OutboxRetention(0))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("jobsite.messaging.retention.outbox-days");
    assertThatThrownBy(() -> new OutboxRetention(-1)).isInstanceOf(IllegalArgumentException.class);
    assertThat(new OutboxRetention(1).days()).isEqualTo(1);
    assertThatThrownBy(() -> OutboxRetention.defaults().cutoff(null))
        .isInstanceOf(NullPointerException.class);
  }

  @Test
  @DisplayName("a PUBLISHED row is expired strictly before the cutoff, not at or after it")
  void publishedBoundary() {
    OutboxRetention r = OutboxRetention.defaults();
    Instant cutoff = r.cutoff(NOW);
    assertThat(r.isExpired(true, cutoff.minusMillis(1), NOW)).isTrue();
    assertThat(r.isExpired(true, cutoff, NOW)).isFalse();
    assertThat(r.isExpired(true, cutoff.plusMillis(1), NOW)).isFalse();
  }

  @Test
  @DisplayName("an unpublished (PENDING or failing) row is never expired, however old")
  void unpublishedKept() {
    OutboxRetention r = OutboxRetention.defaults();
    Instant old = NOW.minus(Duration.ofDays(400));
    assertThat(r.isExpired(false, old, NOW)).isFalse();
    assertThat(r.isExpired(false, null, NOW)).isFalse();
    assertThat(r.isExpired(true, null, NOW)).isFalse();
  }
}
