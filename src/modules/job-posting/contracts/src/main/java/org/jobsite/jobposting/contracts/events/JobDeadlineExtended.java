package org.jobsite.jobposting.contracts.events;

import java.time.LocalDate;
import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.buildingblocks.contracts.IntegrationEventType;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;

/**
 * Event Map #24 JobDeadlineExtended.
 *
 * <p>Published by {@code ExtendDeadline} (ACTIVE or PAUSED).
 *
 * @param jobPostingId the posting
 * @param newDeadline the new deadline
 */
@IntegrationEventType(name = "JobDeadlineExtended", version = 1, aggregateType = "JobPosting")
public record JobDeadlineExtended(JobPostingId jobPostingId, LocalDate newDeadline)
    implements IntegrationEvent {

  /** Partition key: the job posting. */
  @Override
  public String aggregateId() {
    return jobPostingId.value().toString();
  }
}
