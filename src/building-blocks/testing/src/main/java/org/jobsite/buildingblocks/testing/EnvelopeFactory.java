package org.jobsite.buildingblocks.testing;

import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.buildingblocks.contracts.IntegrationEventType;
import org.jobsite.buildingblocks.contracts.IntegrationEvents;
import org.jobsite.buildingblocks.domain.IdGenerator;

/**
 * Builds {@link EventEnvelope}s for subscriber tests (Foundations §5.9), filled exactly as the
 * outbox publisher fills them (§5.8): event id from the {@link IdGenerator}, {@code occurredAt}
 * from the {@link Clock}, type/version/aggregate type from {@link IntegrationEventType}, aggregate
 * id from the event.
 */
public final class EnvelopeFactory {

  /** Instant of the default clock. */
  public static final Instant DEFAULT_INSTANT = Instant.parse("2026-01-01T00:00:00Z");

  private final Clock clock;
  private final IdGenerator ids;

  /** Uses the given clock and id generator (share them with the code under test). */
  public EnvelopeFactory(Clock clock, IdGenerator ids) {
    this.clock = Objects.requireNonNull(clock, "clock");
    this.ids = Objects.requireNonNull(ids, "ids");
  }

  /**
   * A {@link MutableClock} at {@link #DEFAULT_INSTANT} and a {@link SequentialIdGenerator} starting
   * at {@code 0x10000}, so its ids do not collide with a test's own default generator.
   */
  public EnvelopeFactory() {
    this(new MutableClock(DEFAULT_INSTANT), new SequentialIdGenerator(0x10000));
  }

  /** An envelope starting a new journey: new correlation id, no causation. */
  public <E extends IntegrationEvent> EventEnvelope<E> envelope(E event) {
    return envelope(event, ids.newUuid(), null);
  }

  /** An envelope with the given correlation and causation ids ({@code causationId} nullable). */
  public <E extends IntegrationEvent> EventEnvelope<E> envelope(
      E event, UUID correlationId, UUID causationId) {
    Objects.requireNonNull(event, "event");
    IntegrationEventType type = IntegrationEvents.typeOf(event.getClass());
    return new EventEnvelope<>(
        ids.newUuid(),
        type.name(),
        type.version(),
        clock.instant(),
        type.aggregateType(),
        event.aggregateId(),
        correlationId,
        causationId,
        event);
  }

  /** An envelope caused by {@code cause}: same correlation id, causation = the cause's event id. */
  public <E extends IntegrationEvent> EventEnvelope<E> causedBy(EventEnvelope<?> cause, E event) {
    Objects.requireNonNull(cause, "cause");
    return envelope(event, cause.correlationId(), cause.eventId());
  }
}
