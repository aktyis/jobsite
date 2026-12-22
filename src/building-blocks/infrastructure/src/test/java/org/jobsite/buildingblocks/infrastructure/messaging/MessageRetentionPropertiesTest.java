package org.jobsite.buildingblocks.infrastructure.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;

/** {@code jobsite.messaging.retention.*} defaults, validation and binding (P3-OUTBOX-PII). */
class MessageRetentionPropertiesTest {

  @Test
  @DisplayName("defaults: 14 days outbox, 14 days inbox payloads, every hour, 1000 rows")
  void defaults() {
    MessageRetentionProperties p = MessageRetentionProperties.defaults();
    assertThat(p.outboxDays()).isEqualTo(14);
    assertThat(p.inboxPayloadDays()).isEqualTo(14);
    assertThat(p.interval()).isEqualTo(Duration.ofHours(1));
    assertThat(p.batchSize()).isEqualTo(1000);
    assertThat(p.outbox().days()).isEqualTo(14);
    assertThat(p.inboxPayload().days()).isEqualTo(14);
  }

  @Test
  @DisplayName("binds from jobsite.messaging.retention.* (kebab case); missing keys keep defaults")
  void binding() {
    Binder binder =
        new Binder(
            new MapConfigurationPropertySource(
                Map.of(
                    "jobsite.messaging.retention.outbox-days", "30",
                    "jobsite.messaging.retention.inbox-payload-days", "7",
                    "jobsite.messaging.retention.interval", "15m")));

    MessageRetentionProperties p =
        binder.bindOrCreate("jobsite.messaging.retention", MessageRetentionProperties.class);

    assertThat(p.outbox().days()).isEqualTo(30);
    assertThat(p.inboxPayload().days()).isEqualTo(7);
    assertThat(p.interval()).isEqualTo(Duration.ofMinutes(15));
    assertThat(p.batchSize()).isEqualTo(1000);
  }

  @Test
  @DisplayName("days < 1, a non-positive interval and batch size < 1 are rejected")
  void validation() {
    assertThatThrownBy(() -> new MessageRetentionProperties(0, null, null, null))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("outbox-days");
    assertThatThrownBy(() -> new MessageRetentionProperties(null, 0, null, null))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("inbox-payload-days");
    assertThatThrownBy(() -> new MessageRetentionProperties(null, null, Duration.ZERO, null))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("interval");
    assertThatThrownBy(
            () -> new MessageRetentionProperties(null, null, Duration.ofSeconds(-1), null))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new MessageRetentionProperties(null, null, null, 0))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("batch-size");
    assertThat(new MessageRetentionProperties(1, 1, Duration.ofMillis(1), 1).batchSize())
        .isEqualTo(1);
  }
}
