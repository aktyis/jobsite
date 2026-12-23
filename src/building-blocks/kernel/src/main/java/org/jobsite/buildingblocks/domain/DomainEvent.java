package org.jobsite.buildingblocks.domain;

import java.time.Instant;

/**
 * Module-internal domain event (Foundations §3.2): a past-tense {@code record} in {@code
 * <module>.domain.event}, raised by an aggregate through {@link AggregateRoot#raise(DomainEvent)}.
 * Integration events for other modules are a different type ({@code IntegrationEvent}).
 */
public interface DomainEvent {

  /** When the change happened (the {@code Instant now} the aggregate method received). */
  Instant occurredAt();
}
