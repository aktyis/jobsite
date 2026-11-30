package org.jobsite.archfixture.broken.beta.contracts.events;

import org.jobsite.archfixture.kernel.contracts.IntegrationEvent;
import org.jobsite.archfixture.kernel.contracts.IntegrationEventType;

/** R16: same event name as alpha's AlphaDup. */
@IntegrationEventType(name = "AlphaDup", aggregateType = "Beta")
public record AlphaDup(String aggregateId) implements IntegrationEvent {}
