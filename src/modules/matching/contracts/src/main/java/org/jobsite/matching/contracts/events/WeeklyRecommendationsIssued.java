package org.jobsite.matching.contracts.events;

import java.util.List;
import java.util.UUID;
import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.buildingblocks.contracts.IntegrationEventType;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/**
 * Event Map #16 WeeklyRecommendationsIssued.
 *
 * <p>The weekly batch issued at least one recommendation to a seeker. Partition key: {@code
 * jobSeekerId}.
 *
 * @param jobSeekerId the seeker
 * @param recommendationIds the issued recommendations (at most 10)
 */
@IntegrationEventType(
    name = "WeeklyRecommendationsIssued",
    version = 1,
    aggregateType = "Recommendation")
public record WeeklyRecommendationsIssued(JobSeekerId jobSeekerId, List<UUID> recommendationIds)
    implements IntegrationEvent {

  @Override
  public String aggregateId() {
    return jobSeekerId.toString();
  }
}
