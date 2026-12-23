package org.jobsite.jobseekerprofile.contracts.events;

import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.buildingblocks.contracts.IntegrationEventType;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/**
 * Event Map #2 OnboardingLevelCompleted.
 *
 * <p>Published by {@code CompleteOnboardingLevel}.
 *
 * @param jobSeekerId the seeker
 * @param level the completed onboarding level (1, 2 or 3)
 */
@IntegrationEventType(name = "OnboardingLevelCompleted", version = 1, aggregateType = "JobSeeker")
public record OnboardingLevelCompleted(JobSeekerId jobSeekerId, int level)
    implements IntegrationEvent {

  /** Partition key: the job seeker. */
  @Override
  public String aggregateId() {
    return jobSeekerId.value().toString();
  }
}
