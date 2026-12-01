package org.jobsite.buildingblocks.contracts;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * An integration event with its metadata (Foundations §6.1, TD §2.1). Built by the kernel's outbox
 * publisher; subscribers receive it in {@code IntegrationEventHandler.handle}.
 *
 * <p>K-30: every field except {@code causationId} is required; {@code version >= 1}.
 *
 * @param eventId unique per event; the dedupe key
 * @param eventType Event Map name
 * @param version schema version, at least 1
 * @param occurredAt publish time (injected clock)
 * @param aggregateType Tactical Design aggregate root name
 * @param aggregateId ordering / partition key
 * @param correlationId one user journey (K-44)
 * @param causationId the event or command that caused it; may be {@code null}
 * @param payload the event record
 * @param <E> event type
 */
public record EventEnvelope<E extends IntegrationEvent>(
    UUID eventId,
    String eventType,
    int version,
    Instant occurredAt,
    String aggregateType,
    String aggregateId,
    UUID correlationId,
    UUID causationId,
    E payload) {

  /** Validates the fields (K-30). */
  public EventEnvelope {
    Objects.requireNonNull(eventId, "eventId");
    Objects.requireNonNull(eventType, "eventType");
    Objects.requireNonNull(occurredAt, "occurredAt");
    Objects.requireNonNull(aggregateType, "aggregateType");
    Objects.requireNonNull(aggregateId, "aggregateId");
    Objects.requireNonNull(correlationId, "correlationId");
    Objects.requireNonNull(payload, "payload");
    if (version < 1) {
      throw new IllegalArgumentException("event version must be >= 1, was " + version);
    }
  }
}
