package org.jobsite.buildingblocks.application.messaging;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;

/**
 * Retention of handled inbox rows (questions.md §M G1-RET): a {@link InboxStatus#PROCESSED} row is
 * deleted once it was processed more than {@code days} days ago. {@link InboxStatus#FAILED}, {@link
 * InboxStatus#REJECTED}, {@link InboxStatus#DEAD} and {@link InboxStatus#RECEIVED} rows are kept:
 * they are open, blocking or needed for diagnosis.
 *
 * <p>Deleting a PROCESSED row gives up dedupe (K-60) for that event after the retention period; the
 * outbox never redelivers a PUBLISHED row, so only a manual re-send could be handled twice.
 *
 * @param days retention period in days, at least 1 (property {@code kernel.inbox-retention-days})
 */
public record InboxRetention(int days) {

  /** Default retention period (G1-RET). */
  public static final int DEFAULT_DAYS = 30;

  /** The only status whose rows are deleted. */
  public static final InboxStatus DELETED_STATUS = InboxStatus.PROCESSED;

  /** Rejects a period below one day. */
  public InboxRetention {
    if (days < 1) {
      throw new IllegalArgumentException("kernel.inbox-retention-days must be >= 1, was " + days);
    }
  }

  /** The default retention of {@value #DEFAULT_DAYS} days. */
  public static InboxRetention defaults() {
    return new InboxRetention(DEFAULT_DAYS);
  }

  /** The retention period. */
  public Duration period() {
    return Duration.ofDays(days);
  }

  /** Rows processed strictly before this instant are deleted. */
  public Instant cutoff(Instant now) {
    return Objects.requireNonNull(now, "now").minus(period());
  }

  /**
   * Whether a row with this status and processing time is deleted at {@code now}.
   *
   * @param processedAt when the row was handled; {@code null} for a row never handled
   */
  public boolean isExpired(InboxStatus status, Instant processedAt, Instant now) {
    Objects.requireNonNull(status, "status");
    return status == DELETED_STATUS && processedAt != null && processedAt.isBefore(cutoff(now));
  }
}
