package org.jobsite.jobdiscovery.contracts.events;

import java.util.Objects;
import java.util.UUID;
import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.buildingblocks.contracts.IntegrationEventType;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/**
 * Event Map #29 JobSearched.
 *
 * <p>Published by {@code SearchJobs} (BC-12 §8.1), low criticality. JD always emits it; BC-10
 * applies consent (G-XQ-32). Partition key = {@code searcherId}, else {@code guestSessionId}, else
 * {@code "anonymous"}.
 *
 * @param searcherId the searching seeker; {@code null} unless the viewer is a job seeker
 * @param guestSessionId the {@code X-Guest-Session-Id} header, or {@code null}
 * @param criteria the search criteria
 * @param resultCount number of hits
 */
@IntegrationEventType(name = "JobSearched", version = 1, aggregateType = "JobSearch")
public record JobSearched(
    JobSeekerId searcherId, UUID guestSessionId, SearchCriteriaPayload criteria, int resultCount)
    implements IntegrationEvent {

  /** Partition key used when neither a seeker nor a guest session is known. */
  public static final String ANONYMOUS = "anonymous";

  /** Rejects missing criteria and a negative result count. */
  public JobSearched {
    Objects.requireNonNull(criteria, "criteria");
    if (resultCount < 0) {
      throw new IllegalArgumentException("resultCount must be >= 0, was " + resultCount);
    }
  }

  @Override
  public String aggregateId() {
    if (searcherId != null) {
      return searcherId.toString();
    }
    return guestSessionId != null ? guestSessionId.toString() : ANONYMOUS;
  }
}
