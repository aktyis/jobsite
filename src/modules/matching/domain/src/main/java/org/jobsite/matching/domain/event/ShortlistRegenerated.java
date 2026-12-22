package org.jobsite.matching.domain.event;

import java.time.Instant;
import java.util.Set;
import org.jobsite.buildingblocks.domain.DomainEvent;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/** Internal: a shortlist was generated for the first time or gained new seekers (becomes #15). */
public record ShortlistRegenerated(
    JobPostingId jobPostingId, int candidateCount, Set<JobSeekerId> newlyAdded, Instant occurredAt)
    implements DomainEvent {

  public ShortlistRegenerated {
    newlyAdded = Set.copyOf(newlyAdded);
  }
}
