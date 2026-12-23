package org.jobsite.jobseekerprofile.contracts.events;

import java.time.Instant;
import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.buildingblocks.contracts.IntegrationEventType;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/**
 * Event Map #48 JobSeekerReactivated.
 *
 * <p>Published by {@code ReactivateJobSeeker} (self or admin, G-EV-01).
 *
 * @param jobSeekerId the seeker
 * @param byAdmin {@code true} when an administrator reactivated the seeker
 * @param reactivatedAt time of the reactivation
 */
@IntegrationEventType(name = "JobSeekerReactivated", version = 1, aggregateType = "JobSeeker")
public record JobSeekerReactivated(JobSeekerId jobSeekerId, boolean byAdmin, Instant reactivatedAt)
    implements IntegrationEvent {

  /** Partition key: the job seeker. */
  @Override
  public String aggregateId() {
    return jobSeekerId.value().toString();
  }
}
