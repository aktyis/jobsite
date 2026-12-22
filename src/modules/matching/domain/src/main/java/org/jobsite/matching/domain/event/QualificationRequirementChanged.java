package org.jobsite.matching.domain.event;

import java.time.Instant;
import org.jobsite.buildingblocks.domain.DomainEvent;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;

/** Internal: the per-job qualification requirement changed (refreshes the shortlist). */
public record QualificationRequirementChanged(JobPostingId jobPostingId, Instant occurredAt)
    implements DomainEvent {}
