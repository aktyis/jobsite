package org.jobsite.jobseekerprofile.contracts.events;

import java.time.Instant;
import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.buildingblocks.contracts.IntegrationEventType;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/**
 * Event Map #47 BehaviorConsentChanged.
 *
 * <p>Published by {@code ChangeBehaviorConsent}.
 *
 * @param jobSeekerId the seeker
 * @param consentGiven whether behaviour tracking is now allowed
 * @param changedAt time of the change
 */
@IntegrationEventType(name = "BehaviorConsentChanged", version = 1, aggregateType = "JobSeeker")
public record BehaviorConsentChanged(
    JobSeekerId jobSeekerId, boolean consentGiven, Instant changedAt) implements IntegrationEvent {

  /** Partition key: the job seeker. */
  @Override
  public String aggregateId() {
    return jobSeekerId.value().toString();
  }
}
