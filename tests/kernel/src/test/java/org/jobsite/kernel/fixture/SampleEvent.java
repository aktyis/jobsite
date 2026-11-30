package org.jobsite.kernel.fixture;

import java.time.Instant;
import org.jobsite.buildingblocks.domain.DomainEvent;

/** Test-only domain event. */
public record SampleEvent(String label, Instant occurredAt) implements DomainEvent {}
