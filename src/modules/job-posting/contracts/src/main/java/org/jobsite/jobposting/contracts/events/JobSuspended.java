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
 * <p>The payload carries a closed reason code, never the moderator's free text (§Q P3-BC07-P01,
 * G-W2 P3-OUTBOX-PII (c)). Changed in place at version 1 before any publisher or consumer existed;
 * a documented exception to Q-PROC-01 (build/reviews/BC-07.contract-28.arch.md).
 *
 * @param jobPostingId the posting
 * @param reasonCode the closed suspension reason code
 * @param moderatorId the moderating administrator
 */
@IntegrationEventType(name = "JobSuspended", version = 1, aggregateType = "JobPosting")
public record JobSuspended(
    JobPostingId jobPostingId, JobSuspensionReason reasonCode, AdminId moderatorId)
    implements IntegrationEvent {

  /** Partition key: the job posting. */
  @Override
  public String aggregateId() {
    return jobPostingId.value().toString();
  }
}
