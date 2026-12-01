package org.jobsite.jobdiscovery.contracts.events;

import java.util.Objects;
import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.buildingblocks.contracts.IntegrationEventType;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/**
 * Event Map #31 JobSaved.
 *
 * <p>Published by {@code ToggleSavedJob} when the job was added to the Interested List (BC-12
 * §8.1); removal publishes nothing. Partition key = {@code jobSeekerId}.
 *
 * @param jobSeekerId the seeker (Interested List id)
 * @param jobPostingId the saved job
 */
@IntegrationEventType(name = "JobSaved", version = 1, aggregateType = "InterestedList")
public record JobSaved(JobSeekerId jobSeekerId, JobPostingId jobPostingId)
    implements IntegrationEvent {

  /** Rejects missing fields. */
  public JobSaved {
    Objects.requireNonNull(jobSeekerId, "jobSeekerId");
    Objects.requireNonNull(jobPostingId, "jobPostingId");
  }

  @Override
  public String aggregateId() {
    return jobSeekerId.toString();
  }
}
