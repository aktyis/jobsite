package org.jobsite.buildingblocks.application.messaging;

import java.util.Objects;
import java.util.UUID;
import org.jobsite.buildingblocks.application.ModuleId;
import org.jobsite.buildingblocks.contracts.EventEnvelope;

/**
 * An inbox row (Foundations §5.7, §6.3).
 *
 * @param eventId the event id (with {@code handlerName} the primary key)
 * @param handlerName the subscribing handler
 * @param source the publishing module
 * @param sourcePosition the event's position in the source outbox (order per aggregate)
 * @param envelope the event with its metadata
 * @param attempts handling attempts so far
 * @param status current status
 */
public record InboxRecord(
    UUID eventId,
    String handlerName,
    ModuleId source,
    long sourcePosition,
    EventEnvelope<?> envelope,
    int attempts,
    InboxStatus status) {

  /** Requires every reference field. */
  public InboxRecord {
    Objects.requireNonNull(eventId, "eventId");
    Objects.requireNonNull(handlerName, "handlerName");
    Objects.requireNonNull(source, "source");
    Objects.requireNonNull(envelope, "envelope");
    Objects.requireNonNull(status, "status");
  }
}
