package org.jobsite.matching.domain.event;

import java.time.Instant;
import org.jobsite.buildingblocks.domain.DomainEvent;
import org.jobsite.matching.domain.model.PolicyVersionNumber;

/** Internal: a new policy version became active. */
public record MatchingPolicyChanged(PolicyVersionNumber version, Instant occurredAt)
    implements DomainEvent {}
