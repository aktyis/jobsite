package org.jobsite.buildingblocks.infrastructure.messaging;

import java.time.Duration;
import org.jobsite.buildingblocks.application.messaging.InboxRetention;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * {@code kernel.inbox-retention-*} (questions.md §M G1-RET).
 *
 * <p>An application property, not a BC-14 system setting: the kernel must not depend on a module
 * (R12) and BC-14 setting keys must start with a module folder (G-XQ-15).
 *
 * @param inboxRetentionDays PROCESSED inbox rows older than this many days are deleted (default 30)
 * @param inboxRetentionInterval delay between two retention runs (default 1 hour)
 * @param inboxRetentionBatchSize rows deleted per statement (default 1000)
 */
@ConfigurationProperties("kernel")
public record InboxRetentionProperties(
    Integer inboxRetentionDays, Duration inboxRetentionInterval, Integer inboxRetentionBatchSize) {

  /** Default delay between two runs. */
  public static final Duration DEFAULT_INTERVAL = Duration.ofHours(1);

  /** Default rows per delete statement. */
  public static final int DEFAULT_BATCH_SIZE = 1000;

  /** Applies the defaults and validates. */
  public InboxRetentionProperties {
    inboxRetentionDays =
        inboxRetentionDays == null ? InboxRetention.DEFAULT_DAYS : inboxRetentionDays;
    inboxRetentionInterval =
        inboxRetentionInterval == null ? DEFAULT_INTERVAL : inboxRetentionInterval;
    inboxRetentionBatchSize =
        inboxRetentionBatchSize == null ? DEFAULT_BATCH_SIZE : inboxRetentionBatchSize;
    if (inboxRetentionDays < 1) {
      throw new IllegalArgumentException("kernel.inbox-retention-days must be >= 1");
    }
    if (inboxRetentionInterval.isNegative() || inboxRetentionInterval.isZero()) {
      throw new IllegalArgumentException("kernel.inbox-retention-interval must be > 0");
    }
    if (inboxRetentionBatchSize < 1) {
      throw new IllegalArgumentException("kernel.inbox-retention-batch-size must be >= 1");
    }
  }

  /** All defaults. */
  public static InboxRetentionProperties defaults() {
    return new InboxRetentionProperties(null, null, null);
  }

  /** The retention rule. */
  public InboxRetention retention() {
    return new InboxRetention(inboxRetentionDays);
  }
}
