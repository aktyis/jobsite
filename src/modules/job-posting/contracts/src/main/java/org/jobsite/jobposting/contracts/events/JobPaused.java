package org.jobsite.jobposting.contracts.events;

import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.buildingblocks.contracts.IntegrationEventType;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;

/**
 * Event Map #25 JobPaused.
 *
 * <p>Published by {@code PauseJobPosting} and {@code PauseForEmployerDeactivation}.
 *
 * @param jobPostingId the posting
 */
@IntegrationEventType(name = "JobPaused", version = 1, aggregateType = "JobPosting")
public record JobPaused(JobPostingId jobPostingId) implements IntegrationEvent {

  /** Partition key: the job posting. */
  @Override
  public String aggregateId() {
    return jobPostingId.value().toString();
  }
}
