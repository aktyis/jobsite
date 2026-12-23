package org.jobsite.archfixture.broken.alpha.domain.model;

import java.time.Instant;
import org.jobsite.archfixture.kernel.domain.DomainEvent;

/** N02: domain events live in domain.event. */
public record EventInModel(Instant occurredAt) implements DomainEvent {}
