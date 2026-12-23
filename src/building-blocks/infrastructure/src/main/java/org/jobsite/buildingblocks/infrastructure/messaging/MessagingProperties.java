package org.jobsite.buildingblocks.infrastructure.messaging;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * {@code jobsite.messaging.*} (Foundations §6.2, §6.3, §7.2).
 *
 * @param relayPollInterval outbox polling delay (default 200 ms; {@code it}: 50 ms)
 * @param inboxPollInterval inbox polling delay (default 200 ms; {@code it}: 50 ms)
 * @param maxAttempts inbox attempts before a row becomes DEAD (default 10)
 * @param batchSize rows per poll (default 100)
 * @param maxConcurrentRounds messaging rounds running at once; default derived from the connection
 *     pool ({@link RoundLimiter})
 */
@ConfigurationProperties("jobsite.messaging")
public record MessagingProperties(
    Duration relayPollInterval,
    Duration inboxPollInterval,
    Integer maxAttempts,
    Integer batchSize,
    Integer maxConcurrentRounds) {

  /** Applies the defaults and validates. */
  public MessagingProperties {
    relayPollInterval = relayPollInterval == null ? Duration.ofMillis(200) : relayPollInterval;
    inboxPollInterval = inboxPollInterval == null ? Duration.ofMillis(200) : inboxPollInterval;
    maxAttempts = maxAttempts == null ? 10 : maxAttempts;
    batchSize = batchSize == null ? 100 : batchSize;
    if (relayPollInterval.isNegative() || relayPollInterval.isZero()) {
      throw new IllegalArgumentException("jobsite.messaging.relay-poll-interval must be > 0");
    }
    if (inboxPollInterval.isNegative() || inboxPollInterval.isZero()) {
      throw new IllegalArgumentException("jobsite.messaging.inbox-poll-interval must be > 0");
    }
    if (maxAttempts < 1) {
      throw new IllegalArgumentException("jobsite.messaging.max-attempts must be >= 1");
    }
    if (maxConcurrentRounds != null && maxConcurrentRounds < 1) {
      throw new IllegalArgumentException("jobsite.messaging.max-concurrent-rounds must be >= 1");
    }
    if (maxConcurrentRounds != null && maxConcurrentRounds < 1) {
      throw new IllegalArgumentException("jobsite.messaging.max-concurrent-rounds must be >= 1");
    }
    if (batchSize < 1) {
      throw new IllegalArgumentException("jobsite.messaging.batch-size must be >= 1");
    }
  }

  /** All defaults. */
  public static MessagingProperties defaults() {
    return new MessagingProperties(null, null, null, null, null);
  }
}
