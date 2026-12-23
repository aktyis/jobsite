package org.jobsite.cvjobanalysis.domain.event;

import java.time.Instant;
import org.jobsite.buildingblocks.domain.DomainEvent;
import org.jobsite.cvjobanalysis.domain.model.ParsedResumeId;

/** A parse reached PARSED: counts only. */
public record ResumeParseCompleted(
    ParsedResumeId parsedResumeId, int fieldCount, int needsReviewCount, Instant occurredAt)
    implements DomainEvent {}
