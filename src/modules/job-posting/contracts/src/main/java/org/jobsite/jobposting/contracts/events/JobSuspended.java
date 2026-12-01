package org.jobsite.jobposting.contracts.events;

import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.buildingblocks.contracts.IntegrationEventType;
import org.jobsite.buildingblocks.sharedkernel.AdminId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;

/**
 * Event Map #28 JobSuspended.
 *
 * <p>Published by {@code SuspendJobPosting} (BC-14 moderation).
 *
 * @param jobPostingId the posting
 * @param reason the moderator's reason
 * @param moderatorId the moderating administrator
 */
@IntegrationEventType(name = "JobSuspended", version = 1, aggregateType = "JobPosting")
public record JobSuspended(JobPostingId jobPostingId, String reason, AdminId moderatorId)
    implements IntegrationEvent {

  /** Partition key: the job posting. */
  @Override
  public String aggregateId() {
    return jobPostingId.value().toString();
  }
}
