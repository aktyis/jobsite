package org.jobsite.cvjobanalysis.domain.event;

import java.time.Instant;
import org.jobsite.buildingblocks.domain.DomainEvent;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;

/** A job requirement profile was built or rebuilt. */
public record JobRequirementProfileRebuilt(
    JobPostingId jobPostingId, int profileVersion, Instant occurredAt) implements DomainEvent {}
