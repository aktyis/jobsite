package org.jobsite.buildingblocks.infrastructure.messaging;

import java.time.Duration;
import org.jobsite.buildingblocks.application.messaging.InboxPayloadRetention;
import org.jobsite.buildingblocks.application.messaging.OutboxRetention;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * {@code jobsite.messaging.retention.*} (questions.md P3-OUTBOX-PII, decided at G-W2): retention of
 * event payloads in the outbox and the inbox, run by {@link MessageRetentionJob}.
 *
 * <p><b>The 14-day defaults are pending legal/privacy confirmation</b> (G-W2: "legal/privacy to
 * confirm N"). An application property, not a BC-14 system setting (same reason as {@link
 * InboxRetentionProperties}: the kernel must not depend on a module, R12).
 *
 * @param outboxDays PUBLISHED outbox rows published more than this many days ago are deleted
 *     (default 14)
 * @param inboxPayloadDays payloads of PROCESSED and REJECTED inbox rows handled more than this many
 *     days ago are scrubbed (default 14)
 * @param interval delay between two retention runs (default 1 hour; the first run is one interval
 *     after startup)
 * @param batchSize rows deleted or scrubbed per statement (default 1000)
 */
@ConfigurationProperties("jobsite.messaging.retention")
public record MessageRetentionProperties(
    Integer outboxDays, Integer inboxPayloadDays, Duration interval, Integer batchSize) {

  /** Default delay between two runs. */
  public static final Duration DEFAULT_INTERVAL = Duration.ofHours(1);

  /** Default rows per statement. */
  public static final int DEFAULT_BATCH_SIZE = 1000;

  /** Applies the defaults and validates. */
  public MessageRetentionProperties {
    outboxDays = outboxDays == null ? OutboxRetention.DEFAULT_DAYS : outboxDays;
    inboxPayloadDays =
        inboxPayloadDays == null ? InboxPayloadRetention.DEFAULT_DAYS : inboxPayloadDays;
    interval = interval == null ? DEFAULT_INTERVAL : interval;
    batchSize = batchSize == null ? DEFAULT_BATCH_SIZE : batchSize;
    if (outboxDays < 1) {
      throw new IllegalArgumentException("jobsite.messaging.retention.outbox-days must be >= 1");
    }
    if (inboxPayloadDays < 1) {
      throw new IllegalArgumentException(
          "jobsite.messaging.retention.inbox-payload-days must be >= 1");
    }
    if (interval.isNegative() || interval.isZero()) {
      throw new IllegalArgumentException("jobsite.messaging.retention.interval must be > 0");
    }
    if (batchSize < 1) {
      throw new IllegalArgumentException("jobsite.messaging.retention.batch-size must be >= 1");
    }
  }

  /** All defaults. */
  public static MessageRetentionProperties defaults() {
    return new MessageRetentionProperties(null, null, null, null);
  }

  /** The outbox rule. */
  public OutboxRetention outbox() {
    return new OutboxRetention(outboxDays);
  }

  /** The inbox payload rule. */
  public InboxPayloadRetention inboxPayload() {
    return new InboxPayloadRetention(inboxPayloadDays);
  }
}
