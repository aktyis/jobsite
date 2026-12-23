package org.jobsite.archfixture.broken.alpha.contracts.events;

import org.jobsite.archfixture.kernel.contracts.IntegrationEvent;
import org.jobsite.archfixture.kernel.contracts.IntegrationEventType;

/** R16: annotation name differs from the record name. */
@IntegrationEventType(name = "SomethingElse", aggregateType = "Alpha")
public record MisnamedEvent(String aggregateId) implements IntegrationEvent {}
