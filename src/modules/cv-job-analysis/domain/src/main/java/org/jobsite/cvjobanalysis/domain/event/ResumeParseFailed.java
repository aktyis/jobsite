package org.jobsite.cvjobanalysis.domain.event;

import java.time.Instant;
import org.jobsite.buildingblocks.domain.DomainEvent;
import org.jobsite.cvjobanalysis.domain.model.ParseFailureReason;
import org.jobsite.cvjobanalysis.domain.model.ParsedResumeId;

/** A parse reached FAILED. */
public record ResumeParseFailed(
    ParsedResumeId parsedResumeId, ParseFailureReason reason, Instant occurredAt)
    implements DomainEvent {}
