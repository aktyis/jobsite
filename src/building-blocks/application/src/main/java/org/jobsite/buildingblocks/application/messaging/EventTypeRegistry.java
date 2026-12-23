package org.jobsite.buildingblocks.application.messaging;

import org.jobsite.buildingblocks.contracts.IntegrationEvent;

/** Event type name and version to payload class (Foundations §5.7, §6.5). */
public interface EventTypeRegistry {

  /**
   * The payload class for the event type. Versions are additive (§6.5), so every version maps to
   * the one class.
   *
   * @throws IllegalStateException for an unknown event type
   */
  Class<? extends IntegrationEvent> resolve(String eventType, int version);
}
