package org.jobsite.jobdiscovery.domain.event;

import java.time.Instant;
import org.jobsite.buildingblocks.domain.DomainEvent;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/** A job was added to an Interested List (becomes the integration event JobSaved). */
public record SavedJobAdded(JobSeekerId jobSeekerId, JobPostingId jobPostingId, Instant occurredAt)
    implements DomainEvent {}
