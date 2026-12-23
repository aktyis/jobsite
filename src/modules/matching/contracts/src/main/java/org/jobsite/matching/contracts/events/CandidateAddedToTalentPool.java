package org.jobsite.matching.contracts.events;

import java.util.UUID;
import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.buildingblocks.contracts.IntegrationEventType;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/**
 * Event Map #17 CandidateAddedToTalentPool.
 *
 * <p>An employer saved a candidate to its talent pool. Partition key: {@code employerId}.
 *
 * @param talentPoolId talent pool id, equal to the {@code employerId} UUID
 * @param employerId the employer
 * @param jobSeekerId the candidate
 */
@IntegrationEventType(
    name = "CandidateAddedToTalentPool",
    version = 1,
    aggregateType = "TalentPool")
public record CandidateAddedToTalentPool(
    UUID talentPoolId, EmployerId employerId, JobSeekerId jobSeekerId) implements IntegrationEvent {

  @Override
  public String aggregateId() {
    return employerId.toString();
  }
}
