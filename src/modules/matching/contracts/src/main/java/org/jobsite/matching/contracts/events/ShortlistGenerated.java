package org.jobsite.matching.contracts.events;

import java.util.UUID;
import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.buildingblocks.contracts.IntegrationEventType;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;

/**
 * Event Map #15 ShortlistGenerated.
 *
 * <p>A shortlist was generated for the first time, or new seekers were added (BC11-Q13). Partition
 * key: {@code jobPostingId}.
 *
 * @param shortlistId shortlist id, equal to the {@code jobPostingId} UUID
 * @param jobPostingId the posting
 * @param employerId the employer that owns the posting
 * @param candidateCount number of candidates on the shortlist
 */
@IntegrationEventType(name = "ShortlistGenerated", version = 1, aggregateType = "Shortlist")
public record ShortlistGenerated(
    UUID shortlistId, JobPostingId jobPostingId, EmployerId employerId, int candidateCount)
    implements IntegrationEvent {

  @Override
  public String aggregateId() {
    return jobPostingId.toString();
  }
}
