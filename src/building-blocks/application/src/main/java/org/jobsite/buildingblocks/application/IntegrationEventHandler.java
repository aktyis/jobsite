package org.jobsite.buildingblocks.application;

import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.buildingblocks.domain.Result;

/**
 * Subscriber of an integration event (Foundations §5.5, §6.3). Runs in the subscriber module's
 * inbox transaction with actor {@code SYSTEM}; must be idempotent. {@code Success} marks the inbox
 * row PROCESSED, a {@code Failure} of kind {@code UNAVAILABLE} (or an exception) is retried, any
 * other {@code Failure} marks it REJECTED.
 *
 * @param <E> event type
 */
public interface IntegrationEventHandler<E extends IntegrationEvent> {

  /** The event class (also used to deserialize the payload). */
  Class<E> eventType();

  /** Stable, unique name {@code "<folder>.<HandlerClass>"}, e.g. {@code "matching.OnJobPaused"}. */
  String name();

  /** Handles one delivery of the event. */
  Result<Void> handle(EventEnvelope<E> envelope);
}
