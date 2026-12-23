package org.jobsite.jobseekerprofile.contracts.events;

import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.buildingblocks.contracts.IntegrationEventType;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/**
 * Event Map #7 ProfileVisibilityChanged.
 *
 * <p>Published by {@code ChangeProfileVisibility}.
 *
 * @param jobSeekerId the seeker
 * @param visibility {@code PUBLIC} or {@code PRIVATE}
 */
@IntegrationEventType(name = "ProfileVisibilityChanged", version = 1, aggregateType = "JobSeeker")
public record ProfileVisibilityChanged(JobSeekerId jobSeekerId, String visibility)
    implements IntegrationEvent {

  /** Partition key: the job seeker. */
  @Override
  public String aggregateId() {
    return jobSeekerId.value().toString();
  }
}
