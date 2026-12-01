package org.jobsite.buildingblocks.infrastructure.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** {@code kernel.inbox-retention-*} defaults and validation (questions.md §M G1-RET). */
class InboxRetentionPropertiesTest {

  @Test
  @DisplayName("defaults: 30 days, every hour, 1000 rows per statement")
  void defaults() {
    InboxRetentionProperties p = InboxRetentionProperties.defaults();
    assertThat(p.inboxRetentionDays()).isEqualTo(30);
    assertThat(p.inboxRetentionInterval()).isEqualTo(Duration.ofHours(1));
    assertThat(p.inboxRetentionBatchSize()).isEqualTo(1000);
    assertThat(p.retention().days()).isEqualTo(30);
  }

  @Test
  @DisplayName("configured values win")
  void configured() {
    InboxRetentionProperties p = new InboxRetentionProperties(7, Duration.ofMinutes(5), 50);
    assertThat(p.retention().days()).isEqualTo(7);
    assertThat(p.inboxRetentionInterval()).isEqualTo(Duration.ofMinutes(5));
    assertThat(p.inboxRetentionBatchSize()).isEqualTo(50);
  }

  @Test
  @DisplayName("days < 1, a non-positive interval and batch size < 1 are rejected")
  void validation() {
    assertThatThrownBy(() -> new InboxRetentionProperties(0, null, null))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("inbox-retention-days");
    assertThatThrownBy(() -> new InboxRetentionProperties(null, Duration.ZERO, null))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("inbox-retention-interval");
    assertThatThrownBy(() -> new InboxRetentionProperties(null, Duration.ofSeconds(-1), null))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new InboxRetentionProperties(null, null, 0))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("inbox-retention-batch-size");
    assertThat(new InboxRetentionProperties(1, Duration.ofMillis(1), 1).inboxRetentionDays())
        .isEqualTo(1);
  }
}
