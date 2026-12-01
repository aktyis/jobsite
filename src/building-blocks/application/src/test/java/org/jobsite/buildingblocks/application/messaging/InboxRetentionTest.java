package org.jobsite.buildingblocks.application.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/** questions.md §M G1-RET: only PROCESSED rows older than the retention period are deleted. */
class InboxRetentionTest {

  private static final Instant NOW = Instant.parse("2026-12-01T10:00:00Z");

  @Test
  @DisplayName("default retention is 30 days; period and cutoff follow the days")
  void defaults() {
    InboxRetention r = InboxRetention.defaults();
    assertThat(r.days()).isEqualTo(30).isEqualTo(InboxRetention.DEFAULT_DAYS);
    assertThat(r.period()).isEqualTo(Duration.ofDays(30));
    assertThat(r.cutoff(NOW)).isEqualTo(Instant.parse("2026-11-01T10:00:00Z"));
    assertThat(new InboxRetention(1).cutoff(NOW)).isEqualTo(Instant.parse("2026-11-30T10:00:00Z"));
    assertThat(InboxRetention.DELETED_STATUS).isEqualTo(InboxStatus.PROCESSED);
  }

  @Test
  @DisplayName("days below 1 are rejected; 1 is accepted")
  void validation() {
    assertThatThrownBy(() -> new InboxRetention(0))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("kernel.inbox-retention-days");
    assertThatThrownBy(() -> new InboxRetention(-5)).isInstanceOf(IllegalArgumentException.class);
    assertThat(new InboxRetention(1).days()).isEqualTo(1);
    assertThatThrownBy(() -> InboxRetention.defaults().cutoff(null))
        .isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> InboxRetention.defaults().isExpired(null, NOW, NOW))
        .isInstanceOf(NullPointerException.class);
  }

  @Test
  @DisplayName("a PROCESSED row is expired strictly before the cutoff, not at or after it")
  void processedBoundary() {
    InboxRetention r = InboxRetention.defaults();
    Instant cutoff = r.cutoff(NOW);
    assertThat(r.isExpired(InboxStatus.PROCESSED, cutoff.minusMillis(1), NOW)).isTrue();
    assertThat(r.isExpired(InboxStatus.PROCESSED, cutoff, NOW)).isFalse();
    assertThat(r.isExpired(InboxStatus.PROCESSED, cutoff.plusMillis(1), NOW)).isFalse();
    assertThat(r.isExpired(InboxStatus.PROCESSED, null, NOW)).isFalse();
  }

  @ParameterizedTest
  @EnumSource(
      value = InboxStatus.class,
      names = {"PROCESSED"},
      mode = EnumSource.Mode.EXCLUDE)
  @DisplayName("FAILED, REJECTED, DEAD and RECEIVED rows are never expired")
  void otherStatusesKept(InboxStatus status) {
    assertThat(InboxRetention.defaults().isExpired(status, NOW.minus(Duration.ofDays(365)), NOW))
        .isFalse();
  }
}
