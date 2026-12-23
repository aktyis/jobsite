package org.jobsite.archfixture.broken.alpha.contracts.events;

import org.jobsite.archfixture.kernel.contracts.IntegrationEvent;
import org.jobsite.archfixture.kernel.contracts.IntegrationEventType;

/** R16: same event name as beta's AlphaDup. */
@IntegrationEventType(name = "AlphaDup", aggregateType = "Alpha")
public record AlphaDup(String aggregateId) implements IntegrationEvent {}
