package org.jobsite.jobseekerprofile.contracts.events;

import java.time.Instant;
import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.buildingblocks.contracts.IntegrationEventType;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/**
 * Event Map #8 AccountDeletionRequested.
 *
 * <p>Published by {@code RequestAccountDeletion}, and re-published by the {@code AccountDeletion}
 * process while it is STALLED (G-XQ-18).
 *
 * @param jobSeekerId the seeker
 * @param requestedAt time of the original request
 */
@IntegrationEventType(name = "AccountDeletionRequested", version = 1, aggregateType = "JobSeeker")
public record AccountDeletionRequested(JobSeekerId jobSeekerId, Instant requestedAt)
    implements IntegrationEvent {

  /** Partition key: the job seeker. */
  @Override
  public String aggregateId() {
    return jobSeekerId.value().toString();
  }
}
