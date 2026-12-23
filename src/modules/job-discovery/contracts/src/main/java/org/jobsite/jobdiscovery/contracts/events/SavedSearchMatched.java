package org.jobsite.jobdiscovery.contracts.events;

import java.util.Objects;
import java.util.UUID;
import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.buildingblocks.contracts.IntegrationEventType;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/**
 * Event Map #33 SavedSearchMatched.
 *
 * <p>Published when a newly published job (#22) fits a saved search with alerts on (BC-12 §8.1).
 * Partition key = {@code jobSeekerId}. {@code delivery} is a version 1 field (G-XQ-08).
 *
 * @param jobSeekerId the owner of the saved search
 * @param savedSearchId the matching saved search
 * @param jobPostingId the new job
 * @param delivery {@code IMMEDIATE} or {@code DIGEST}
 */
@IntegrationEventType(name = "SavedSearchMatched", version = 1, aggregateType = "SavedSearch")
public record SavedSearchMatched(
    JobSeekerId jobSeekerId, UUID savedSearchId, JobPostingId jobPostingId, String delivery)
    implements IntegrationEvent {

  /** Rejects missing fields. */
  public SavedSearchMatched {
    Objects.requireNonNull(jobSeekerId, "jobSeekerId");
    Objects.requireNonNull(savedSearchId, "savedSearchId");
    Objects.requireNonNull(jobPostingId, "jobPostingId");
    Objects.requireNonNull(delivery, "delivery");
  }

  @Override
  public String aggregateId() {
    return jobSeekerId.toString();
  }
}
