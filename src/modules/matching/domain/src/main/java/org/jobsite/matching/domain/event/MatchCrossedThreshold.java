package org.jobsite.matching.domain.event;

import java.time.Instant;
import org.jobsite.buildingblocks.domain.DomainEvent;
import org.jobsite.matching.domain.model.MatchId;

/** Internal: a match crossed into ABOVE_THRESHOLD (becomes #14). */
public record MatchCrossedThreshold(MatchId matchId, int overall, Instant occurredAt)
    implements DomainEvent {}
