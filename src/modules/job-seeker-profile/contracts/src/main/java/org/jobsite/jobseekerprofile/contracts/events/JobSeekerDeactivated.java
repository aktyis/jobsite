package org.jobsite.jobseekerprofile.contracts.events;

import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.buildingblocks.contracts.IntegrationEventType;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/**
 * Event Map #9 JobSeekerDeactivated.
 *
 * <p>Published by {@code DeactivateJobSeeker} (self or admin).
 *
 * @param jobSeekerId the seeker
 * @param reason the deactivation reason
 * @param byAdmin {@code true} when an administrator deactivated the seeker
 */
@IntegrationEventType(name = "JobSeekerDeactivated", version = 1, aggregateType = "JobSeeker")
public record JobSeekerDeactivated(JobSeekerId jobSeekerId, String reason, boolean byAdmin)
    implements IntegrationEvent {

  /** Partition key: the job seeker. */
  @Override
  public String aggregateId() {
    return jobSeekerId.value().toString();
  }
}
