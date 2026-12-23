package org.jobsite.cvjobanalysis.contracts.events;

import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.buildingblocks.contracts.IntegrationEventType;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/**
 * Event Map #12 SeekerMatchingProfileUpdated.
 *
 * <p>The seeker matching profile was rebuilt; published only for an eligible seeker whose inputs
 * changed (INV-BC09-13, INV-BC09-23). ID and version only; BC-11 reads the content through {@code
 * MatchingProfileReader} (G-XQ-06). Partition key: {@code jobSeekerId}.
 *
 * @param jobSeekerId the seeker
 * @param profileVersion profile version, starting at 1
 */
@IntegrationEventType(
    name = "SeekerMatchingProfileUpdated",
    version = 1,
    aggregateType = "SeekerAnalysis")
public record SeekerMatchingProfileUpdated(JobSeekerId jobSeekerId, int profileVersion)
    implements IntegrationEvent {

  @Override
  public String aggregateId() {
    return jobSeekerId.toString();
  }
}
