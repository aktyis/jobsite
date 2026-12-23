package org.jobsite.archfixture.broken.alpha.contracts.events;

import org.jobsite.archfixture.kernel.contracts.IntegrationEvent;
import org.jobsite.archfixture.kernel.contracts.IntegrationEventType;

@IntegrationEventType(name = "AlphaCreated", aggregateType = "Alpha")
public record AlphaCreated(String aggregateId) implements IntegrationEvent {}
