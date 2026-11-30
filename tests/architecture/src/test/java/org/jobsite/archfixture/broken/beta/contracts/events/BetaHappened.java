package org.jobsite.archfixture.broken.beta.contracts.events;

import org.jobsite.archfixture.kernel.contracts.IntegrationEvent;
import org.jobsite.archfixture.kernel.contracts.IntegrationEventType;

@IntegrationEventType(name = "BetaHappened", aggregateType = "Beta")
public record BetaHappened(String aggregateId) implements IntegrationEvent {}
