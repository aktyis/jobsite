package org.jobsite.buildingblocks.application.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/** P3-OUTBOX-PII applied to the inbox: payloads of final rows are scrubbed after the period. */
class InboxPayloadRetentionTest {

  private static final Instant NOW = Instant.parse("2026-12-22T10:00:00Z");

  @Test
  @DisplayName("default is the outbox default (14 days); PROCESSED and REJECTED are scrubbed")
  void defaults() {
    InboxPayloadRetention r = InboxPayloadRetention.defaults();
    assertThat(r.days()).isEqualTo(14).isEqualTo(OutboxRetention.DEFAULT_DAYS);
    assertThat(r.period()).isEqualTo(Duration.ofDays(14));
    assertThat(r.cutoff(NOW)).isEqualTo(Instant.parse("2026-12-08T10:00:00Z"));
    assertThat(InboxPayloadRetention.SCRUBBED_STATUSES)
        .containsExactlyInAnyOrder(InboxStatus.PROCESSED, InboxStatus.REJECTED);
  }

  @Test
  @DisplayName("days below 1 are rejected; null status and now are rejected")
  void validation() {
    assertThatThrownBy(() -> new InboxPayloadRetention(0))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("jobsite.messaging.retention.inbox-payload-days");
    assertThat(new InboxPayloadRetention(1).days()).isEqualTo(1);
    assertThatThrownBy(() -> InboxPayloadRetention.defaults().isScrubbed(null, NOW, NOW))
        .isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> InboxPayloadRetention.defaults().cutoff(null))
        .isInstanceOf(NullPointerException.class);
  }

  @ParameterizedTest
  @EnumSource(
      value = InboxStatus.class,
      names = {"PROCESSED", "REJECTED"})
  @DisplayName("a final row is scrubbed strictly before the cutoff, not at or after it")
  void finalBoundary(InboxStatus status) {
    InboxPayloadRetention r = InboxPayloadRetention.defaults();
    Instant cutoff = r.cutoff(NOW);
    assertThat(r.isScrubbed(status, cutoff.minusMillis(1), NOW)).isTrue();
    assertThat(r.isScrubbed(status, cutoff, NOW)).isFalse();
    assertThat(r.isScrubbed(status, cutoff.plusMillis(1), NOW)).isFalse();
    assertThat(r.isScrubbed(status, null, NOW)).isFalse();
  }

  @ParameterizedTest
  @EnumSource(
      value = InboxStatus.class,
      names = {"PROCESSED", "REJECTED"},
      mode = EnumSource.Mode.EXCLUDE)
  @DisplayName("RECEIVED, FAILED and DEAD (replayable) rows keep their payload, however old")
  void openAndDeadKept(InboxStatus status) {
    assertThat(
            InboxPayloadRetention.defaults()
                .isScrubbed(status, NOW.minus(Duration.ofDays(400)), NOW))
        .isFalse();
  }
}
