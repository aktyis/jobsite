package org.jobsite.matching.contracts.events;

import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.buildingblocks.contracts.IntegrationEventType;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/**
 * Event Map #14 MatchGenerated.
 *
 * <p>A match crossed the match threshold upwards. Partition key: the composite {@code matchId}
 * (Foundations §5.4).
 *
 * @param matchId composite id {@code "seekerUuid:jobUuid"}
 * @param jobSeekerId the seeker
 * @param jobPostingId the posting
 * @param matchScore overall score 0..100
 */
@IntegrationEventType(name = "MatchGenerated", version = 1, aggregateType = "Match")
public record MatchGenerated(
    String matchId, JobSeekerId jobSeekerId, JobPostingId jobPostingId, int matchScore)
    implements IntegrationEvent {

  @Override
  public String aggregateId() {
    return matchId;
  }
}
