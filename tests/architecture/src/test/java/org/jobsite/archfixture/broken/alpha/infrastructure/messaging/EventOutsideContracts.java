package org.jobsite.archfixture.broken.alpha.infrastructure.messaging;

import org.jobsite.archfixture.kernel.contracts.IntegrationEvent;
import org.jobsite.archfixture.kernel.contracts.IntegrationEventType;

/** R16: integration events live in contracts.events. */
@IntegrationEventType(name = "EventOutsideContracts", aggregateType = "Alpha")
public record EventOutsideContracts(String aggregateId) implements IntegrationEvent {}
