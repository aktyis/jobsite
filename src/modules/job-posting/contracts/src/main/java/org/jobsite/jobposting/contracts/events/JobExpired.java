package org.jobsite.jobposting.contracts.events;

import java.time.Instant;
import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.buildingblocks.contracts.IntegrationEventType;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;

/**
 * Event Map #26 JobExpired.
 *
 * <p>Published by {@code ExpireJobPosting} (scheduler).
 *
 * @param jobPostingId the posting
 * @param expiredAt expiry time
 */
@IntegrationEventType(name = "JobExpired", version = 1, aggregateType = "JobPosting")
public record JobExpired(JobPostingId jobPostingId, Instant expiredAt) implements IntegrationEvent {

  /** Partition key: the job posting. */
  @Override
  public String aggregateId() {
    return jobPostingId.value().toString();
  }
}
