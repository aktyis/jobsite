package org.jobsite.jobposting.contracts.events;

import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.buildingblocks.contracts.IntegrationEventType;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;

/**
 * Event Map #27 JobArchived.
 *
 * <p>Published by {@code ArchiveJobPosting} and {@code RemoveJobPosting}. An admin removal is #28
 * followed by #27 (G-XQ-42).
 *
 * @param jobPostingId the posting
 */
@IntegrationEventType(name = "JobArchived", version = 1, aggregateType = "JobPosting")
public record JobArchived(JobPostingId jobPostingId) implements IntegrationEvent {

  /** Partition key: the job posting. */
  @Override
  public String aggregateId() {
    return jobPostingId.value().toString();
  }
}
