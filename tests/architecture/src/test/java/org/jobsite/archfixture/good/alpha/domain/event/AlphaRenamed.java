package org.jobsite.archfixture.good.alpha.domain.event;

import java.time.Instant;
import org.jobsite.archfixture.good.alpha.domain.model.AlphaId;
import org.jobsite.archfixture.kernel.domain.DomainEvent;

/** References domain.model while Alpha raises it: the allowed model <-> event cycle (§J Q-2). */
public record AlphaRenamed(AlphaId alphaId, String newValue, Instant occurredAt)
    implements DomainEvent {}
