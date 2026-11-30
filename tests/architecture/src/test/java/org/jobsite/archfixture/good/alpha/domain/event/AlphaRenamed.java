package org.jobsite.archfixture.good.alpha.domain.event;

import java.time.Instant;
import java.util.UUID;
import org.jobsite.archfixture.kernel.domain.DomainEvent;

public record AlphaRenamed(UUID alphaId, String newValue, Instant occurredAt)
    implements DomainEvent {}
