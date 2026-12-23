package org.jobsite.applicationtracking.domain.event;

import java.time.Instant;
import org.jobsite.applicationtracking.domain.model.ApplicationId;
import org.jobsite.applicationtracking.domain.model.ApplicationStatus;
import org.jobsite.buildingblocks.domain.DomainEvent;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/** The status changed (becomes #41); {@code jobSeekerId} is null for a purged application. */
public record ApplicationStatusChangedDomainEvent(
    ApplicationId applicationId,
    JobSeekerId jobSeekerId,
    JobPostingId jobPostingId,
    EmployerId employerId,
    ApplicationStatus from,
    ApplicationStatus to,
    Instant occurredAt)
    implements DomainEvent {}
