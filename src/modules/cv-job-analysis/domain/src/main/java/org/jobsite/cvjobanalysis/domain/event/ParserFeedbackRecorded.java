package org.jobsite.cvjobanalysis.domain.event;

import java.time.Instant;
import org.jobsite.buildingblocks.domain.DomainEvent;
import org.jobsite.cvjobanalysis.domain.model.ExtractedFieldId;
import org.jobsite.cvjobanalysis.domain.model.ParsedResumeId;

/** A field was corrected: the (original, corrected) pair is now stored (FR-84). */
public record ParserFeedbackRecorded(
    ParsedResumeId parsedResumeId, ExtractedFieldId fieldId, Instant occurredAt)
    implements DomainEvent {}
