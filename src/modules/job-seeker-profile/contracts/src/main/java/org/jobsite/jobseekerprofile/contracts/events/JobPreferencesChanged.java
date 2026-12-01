package org.jobsite.jobseekerprofile.contracts.events;

import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.buildingblocks.contracts.IntegrationEventType;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/**
 * Event Map #6 JobPreferencesChanged.
 *
 * <p>Published by {@code SetJobPreferences}.
 *
 * @param jobSeekerId the seeker
 * @param preferences the new preferences
 */
@IntegrationEventType(name = "JobPreferencesChanged", version = 1, aggregateType = "JobSeeker")
public record JobPreferencesChanged(JobSeekerId jobSeekerId, PreferencesPayload preferences)
    implements IntegrationEvent {

  /** Partition key: the job seeker. */
  @Override
  public String aggregateId() {
    return jobSeekerId.value().toString();
  }
}
