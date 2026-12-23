package org.jobsite.matching.contracts.events;

import java.math.BigDecimal;
import java.util.Map;
import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.buildingblocks.contracts.IntegrationEventType;
import org.jobsite.buildingblocks.sharedkernel.AdminId;

/**
 * Event Map #18 MatchingWeightsChanged.
 *
 * <p>The matching policy was adjusted or rolled back. All six fields are version 1 fields
 * (G-XQ-08). Partition key: the singleton policy, {@code "PLATFORM"}.
 *
 * @param weightsVersion the new policy version
 * @param threshold the match threshold of the new version
 * @param changedBy the administrator who made the change
 * @param weights weight per criterion name (SKILLS, EXPERIENCE, EDUCATION, LOCATION, SALARY,
 *     TRAINING)
 * @param reason the reason given for the change
 * @param rolledBackFromVersion the version that was active before a rollback; {@code null} for an
 *     adjustment
 */
@IntegrationEventType(
    name = "MatchingWeightsChanged",
    version = 1,
    aggregateType = "MatchingPolicy")
public record MatchingWeightsChanged(
    int weightsVersion,
    int threshold,
    AdminId changedBy,
    Map<String, BigDecimal> weights,
    String reason,
    Integer rolledBackFromVersion)
    implements IntegrationEvent {

  /** Partition key of the singleton matching policy. */
  public static final String PLATFORM = "PLATFORM";

  @Override
  public String aggregateId() {
    return PLATFORM;
  }
}
