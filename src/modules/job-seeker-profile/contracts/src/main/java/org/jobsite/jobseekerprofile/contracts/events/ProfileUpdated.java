package org.jobsite.jobseekerprofile.contracts.events;

import java.util.List;
import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.buildingblocks.contracts.IntegrationEventType;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/**
 * Event Map #4 ProfileUpdated.
 *
 * <p>Published by {@code CompleteOnboardingLevel}, {@code EditProfileSection} and {@code
 * ApplyParseSuggestions}; not by {@code SetJobPreferences} (G-XQ-30).
 *
 * @param jobSeekerId the seeker
 * @param changedSections names of the changed profile sections
 */
@IntegrationEventType(name = "ProfileUpdated", version = 1, aggregateType = "JobSeeker")
public record ProfileUpdated(JobSeekerId jobSeekerId, List<String> changedSections)
    implements IntegrationEvent {

  /** Partition key: the job seeker. */
  @Override
  public String aggregateId() {
    return jobSeekerId.value().toString();
  }
}
