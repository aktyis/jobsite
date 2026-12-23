package org.jobsite.buildingblocks.application.messaging;

import java.util.Objects;
import org.jobsite.buildingblocks.contracts.EventEnvelope;

/**
 * A pending outbox row (Foundations §5.7, §6.2).
 *
 * @param position the row's position in its module's outbox (delivery order)
 * @param envelope the event with its metadata
 * @param attempts failed delivery attempts so far
 */
public record OutboxRecord(long position, EventEnvelope<?> envelope, int attempts) {

  /** Requires the envelope. */
  public OutboxRecord {
    Objects.requireNonNull(envelope, "envelope");
  }
}
