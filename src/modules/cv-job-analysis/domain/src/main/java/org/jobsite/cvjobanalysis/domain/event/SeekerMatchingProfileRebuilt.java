package org.jobsite.cvjobanalysis.domain.event;

import java.time.Instant;
import org.jobsite.buildingblocks.domain.DomainEvent;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/** A seeker profile was built or rebuilt. */
public record SeekerMatchingProfileRebuilt(
    JobSeekerId jobSeekerId, int profileVersion, Instant occurredAt) implements DomainEvent {}
