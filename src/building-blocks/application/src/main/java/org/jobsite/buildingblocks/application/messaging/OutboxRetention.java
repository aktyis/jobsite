package org.jobsite.buildingblocks.application.messaging;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;

/**
 * Retention of delivered outbox rows (questions.md P3-OUTBOX-PII, option a, decided at G-W2): a
 * PUBLISHED outbox row is deleted once it was published more than {@code days} days ago, so
 * personal values in event payloads do not outlive the subject's purge (INV-15). PENDING rows,
 * including rows whose delivery failed and is being retried, are never deleted; the outbox has no
 * other status.
 *
 * <p>The outbox never redelivers a PUBLISHED row, and every subscriber inbox already holds its own
 * copy, so deleting it loses neither delivery nor dedupe (K-52, K-60).
 *
 * <p><b>The default of {@value #DEFAULT_DAYS} days is pending legal/privacy confirmation</b> (G-W2:
 * "legal/privacy to confirm N"); property {@code jobsite.messaging.retention.outbox-days}.
 *
 * @param days retention period in days, at least 1
 */
public record OutboxRetention(int days) {

  /** Default retention period (G-W2; pending legal/privacy confirmation). */
  public static final int DEFAULT_DAYS = 14;

  /** Rejects a period below one day. */
  public OutboxRetention {
    if (days < 1) {
      throw new IllegalArgumentException(
          "jobsite.messaging.retention.outbox-days must be >= 1, was " + days);
    }
  }

  /** The default retention of {@value #DEFAULT_DAYS} days. */
  public static OutboxRetention defaults() {
    return new OutboxRetention(DEFAULT_DAYS);
  }

  /** The retention period. */
  public Duration period() {
    return Duration.ofDays(days);
  }

  /** Rows published strictly before this instant are deleted. */
  public Instant cutoff(Instant now) {
    return Objects.requireNonNull(now, "now").minus(period());
  }

  /**
   * Whether an outbox row is deleted at {@code now}.
   *
   * @param published whether the row is PUBLISHED
   * @param publishedAt when it was published; {@code null} for a row not yet published
   */
  public boolean isExpired(boolean published, Instant publishedAt, Instant now) {
    return published && publishedAt != null && publishedAt.isBefore(cutoff(now));
  }
}
