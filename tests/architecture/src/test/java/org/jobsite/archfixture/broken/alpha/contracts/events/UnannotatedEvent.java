package org.jobsite.archfixture.broken.alpha.contracts.events;

import org.jobsite.archfixture.kernel.contracts.IntegrationEvent;

/** R16: missing @IntegrationEventType. */
public record UnannotatedEvent(String aggregateId) implements IntegrationEvent {}
