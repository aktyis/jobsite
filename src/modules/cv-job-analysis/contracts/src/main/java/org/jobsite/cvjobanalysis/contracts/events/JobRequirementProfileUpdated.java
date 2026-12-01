package org.jobsite.cvjobanalysis.contracts.events;

import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.buildingblocks.contracts.IntegrationEventType;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;

/**
 * Event Map #13 JobRequirementProfileUpdated.
 *
 * <p>The job requirement profile was rebuilt. ID and version only; BC-11 reads the content through
 * {@code MatchingProfileReader} (G-XQ-06). Partition key: {@code jobPostingId}.
 *
 * @param jobPostingId the posting
 * @param profileVersion profile version, starting at 1
 */
@IntegrationEventType(
    name = "JobRequirementProfileUpdated",
    version = 1,
    aggregateType = "JobAnalysis")
public record JobRequirementProfileUpdated(JobPostingId jobPostingId, int profileVersion)
    implements IntegrationEvent {

  @Override
  public String aggregateId() {
    return jobPostingId.toString();
  }
}
