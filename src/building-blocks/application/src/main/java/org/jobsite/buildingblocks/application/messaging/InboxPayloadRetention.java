package org.jobsite.buildingblocks.application.messaging;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.Set;

/**
 * Retention of event payloads kept in the inbox (questions.md P3-OUTBOX-PII, applied to the inbox):
 * an inbox row keeps a full copy of the event payload, which can hold personal values. Once a row
 * was handled for good ({@link InboxStatus#PROCESSED} or {@link InboxStatus#REJECTED}) more than
 * {@code days} days ago, its payload is <b>scrubbed</b> (replaced by an empty JSON object, {@code
 * payload_scrubbed_at} set) and its error text is cut down to the error code (a REJECTED row keeps
 * {@code "<code>: <message>"}, and the message may hold personal values); the row itself stays.
 *
 * <ul>
 *   <li>Kept: the dedupe key {@code (event_id, handler_name)} (K-60), and the metadata needed for
 *       ordering and diagnosis (type, aggregate, positions, status, error, timestamps). PROCESSED
 *       rows are still deleted whole later by {@link InboxRetention} (G1-RET); REJECTED rows stay.
 *   <li>Never touched: {@link InboxStatus#RECEIVED} and {@link InboxStatus#FAILED} rows (still to
 *       be handled) and {@link InboxStatus#DEAD} rows (may be replayed, which needs the payload).
 * </ul>
 *
 * <p>A scrubbed row is never read as an event again: PROCESSED and REJECTED are final, and replay
 * only takes DEAD rows. <b>The default of {@value #DEFAULT_DAYS} days follows the outbox default
 * and is pending legal/privacy confirmation</b>; property {@code
 * jobsite.messaging.retention.inbox-payload-days}.
 *
 * @param days retention period in days, at least 1
 */
public record InboxPayloadRetention(int days) {

  /** Default retention period, equal to {@link OutboxRetention#DEFAULT_DAYS}. */
  public static final int DEFAULT_DAYS = OutboxRetention.DEFAULT_DAYS;

  /** The final statuses whose payloads are scrubbed. */
  public static final Set<InboxStatus> SCRUBBED_STATUSES =
      Set.of(InboxStatus.PROCESSED, InboxStatus.REJECTED);

  /** Rejects a period below one day. */
  public InboxPayloadRetention {
    if (days < 1) {
      throw new IllegalArgumentException(
          "jobsite.messaging.retention.inbox-payload-days must be >= 1, was " + days);
    }
  }

  /** The default retention of {@value #DEFAULT_DAYS} days. */
  public static InboxPayloadRetention defaults() {
    return new InboxPayloadRetention(DEFAULT_DAYS);
  }

  /** The retention period. */
  public Duration period() {
    return Duration.ofDays(days);
  }

  /** Payloads of rows handled strictly before this instant are scrubbed. */
  public Instant cutoff(Instant now) {
    return Objects.requireNonNull(now, "now").minus(period());
  }

  /**
   * Whether the payload of a row with this status and handling time is scrubbed at {@code now}.
   *
   * @param processedAt when the row was handled; {@code null} for a row never handled
   */
  public boolean isScrubbed(InboxStatus status, Instant processedAt, Instant now) {
    Objects.requireNonNull(status, "status");
    return SCRUBBED_STATUSES.contains(status)
        && processedAt != null
        && processedAt.isBefore(cutoff(now));
  }
}
