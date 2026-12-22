package org.jobsite.matching.domain.event;

import java.time.Instant;
import org.jobsite.buildingblocks.domain.DomainEvent;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/** Internal: a candidate was saved to a talent pool (becomes #17). */
public record CandidateSaved(EmployerId employerId, JobSeekerId jobSeekerId, Instant occurredAt)
    implements DomainEvent {}
