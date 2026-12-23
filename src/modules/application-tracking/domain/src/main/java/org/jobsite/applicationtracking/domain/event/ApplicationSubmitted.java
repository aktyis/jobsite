package org.jobsite.applicationtracking.domain.event;

import java.time.Instant;
import org.jobsite.applicationtracking.domain.model.ApplicationId;
import org.jobsite.buildingblocks.domain.DomainEvent;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/** An application was submitted (becomes #40). */
public record ApplicationSubmitted(
    ApplicationId applicationId,
    JobSeekerId jobSeekerId,
    JobPostingId jobPostingId,
    EmployerId employerId,
    Instant occurredAt)
    implements DomainEvent {}
