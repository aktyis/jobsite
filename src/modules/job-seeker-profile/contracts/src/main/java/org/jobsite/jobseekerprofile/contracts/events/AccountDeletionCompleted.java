package org.jobsite.jobseekerprofile.contracts.events;

import java.time.Instant;
import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.buildingblocks.contracts.IntegrationEventType;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/**
 * Event Map #53 AccountDeletionCompleted.
 *
 * <p>Published when the {@code AccountDeletion} process reaches COMPLETED, before {@code
 * MarkJobSeekerDeleted} (G-EV-06).
 *
 * @param jobSeekerId the seeker
 * @param requestedAt time of the deletion request
 * @param completedAt time all purge acknowledgments were received
 */
@IntegrationEventType(name = "AccountDeletionCompleted", version = 1, aggregateType = "JobSeeker")
public record AccountDeletionCompleted(
    JobSeekerId jobSeekerId, Instant requestedAt, Instant completedAt) implements IntegrationEvent {

  /** Partition key: the job seeker. */
  @Override
  public String aggregateId() {
    return jobSeekerId.value().toString();
  }
}
