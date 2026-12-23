package org.jobsite.jobdiscovery.contracts.events;

import java.util.Objects;
import java.util.UUID;
import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.buildingblocks.contracts.IntegrationEventType;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/**
 * Event Map #30 JobViewed.
 *
 * <p>Published by {@code GetJobDetail} (BC-12 §8.1), low criticality. Partition key = {@code
 * viewerId}, else {@code guestSessionId}, else {@code jobPostingId}.
 *
 * @param viewerId the viewing seeker; {@code null} unless the viewer is a job seeker
 * @param guestSessionId the {@code X-Guest-Session-Id} header, or {@code null}
 * @param jobPostingId the job viewed
 */
@IntegrationEventType(name = "JobViewed", version = 1, aggregateType = "JobView")
public record JobViewed(JobSeekerId viewerId, UUID guestSessionId, JobPostingId jobPostingId)
    implements IntegrationEvent {

  /** Rejects a missing job. */
  public JobViewed {
    Objects.requireNonNull(jobPostingId, "jobPostingId");
  }

  @Override
  public String aggregateId() {
    if (viewerId != null) {
      return viewerId.toString();
    }
    return guestSessionId != null ? guestSessionId.toString() : jobPostingId.toString();
  }
}
