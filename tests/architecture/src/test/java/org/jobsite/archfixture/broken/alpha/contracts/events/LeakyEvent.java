package org.jobsite.archfixture.broken.alpha.contracts.events;

import org.jobsite.archfixture.kernel.contracts.IntegrationEvent;
import org.jobsite.archfixture.kernel.contracts.IntegrationEventType;

/** R18: personal data (nested) in an event payload. */
@IntegrationEventType(name = "LeakyEvent", aggregateType = "Alpha")
public record LeakyEvent(String aggregateId, Contact contact) implements IntegrationEvent {
  public record Contact(String emailAddress) {}
}
