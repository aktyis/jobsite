package org.jobsite.jobdiscovery.contracts.events;

import java.util.Objects;
import java.util.UUID;
import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.buildingblocks.contracts.IntegrationEventType;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/**
 * Event Map #32 SearchSaved.
 *
 * <p>Published by {@code SaveSearch} (BC-12 §8.1). Partition key = {@code jobSeekerId}.
 *
 * @param jobSeekerId the owner of the saved search
 * @param savedSearchId the saved search
 */
@IntegrationEventType(name = "SearchSaved", version = 1, aggregateType = "SavedSearch")
public record SearchSaved(JobSeekerId jobSeekerId, UUID savedSearchId) implements IntegrationEvent {

  /** Rejects missing fields. */
  public SearchSaved {
    Objects.requireNonNull(jobSeekerId, "jobSeekerId");
    Objects.requireNonNull(savedSearchId, "savedSearchId");
  }

  @Override
  public String aggregateId() {
    return jobSeekerId.toString();
  }
}
