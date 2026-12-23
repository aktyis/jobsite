package org.jobsite.buildingblocks.application;

import java.util.Collection;
import org.jobsite.buildingblocks.contracts.IntegrationEvent;

/**
 * Port for publishing integration events (Foundations §5.5, §6.2); implemented by the module's
 * transactional outbox. Publishing outside a command or event-handler transaction, or inside a
 * query, is a bug and throws {@link IllegalStateException} (K-42, K-43).
 */
public interface EventPublisher {

  /** Appends the event to the module's outbox in the current transaction. */
  void publish(IntegrationEvent event);

  /** Appends the events in order. */
  void publishAll(Collection<? extends IntegrationEvent> events);
}
