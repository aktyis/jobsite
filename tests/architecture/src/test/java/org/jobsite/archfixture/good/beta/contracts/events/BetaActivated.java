package org.jobsite.archfixture.good.beta.contracts.events;

import java.util.UUID;
import org.jobsite.archfixture.kernel.contracts.IntegrationEvent;
import org.jobsite.archfixture.kernel.contracts.IntegrationEventType;

@IntegrationEventType(name = "BetaActivated", aggregateType = "Beta")
public record BetaActivated(String aggregateId, UUID betaId) implements IntegrationEvent {}
