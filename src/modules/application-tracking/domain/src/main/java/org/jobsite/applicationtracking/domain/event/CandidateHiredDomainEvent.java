package org.jobsite.applicationtracking.domain.event;

import java.time.Instant;
import org.jobsite.applicationtracking.domain.model.ApplicationId;
import org.jobsite.buildingblocks.domain.DomainEvent;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/** The candidate was hired (becomes #42); {@code occurredAt} is {@code hiredAt}. */
public record CandidateHiredDomainEvent(
    ApplicationId applicationId,
    JobSeekerId jobSeekerId,
    JobPostingId jobPostingId,
    Instant occurredAt)
    implements DomainEvent {}
