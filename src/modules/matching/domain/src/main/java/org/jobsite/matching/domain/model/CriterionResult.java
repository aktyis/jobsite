package org.jobsite.matching.domain.model;

import java.util.Objects;
import org.jobsite.buildingblocks.domain.ValueObject;

/** Result of one criterion; {@code score} is set exactly when the status is SCORED. */
public record CriterionResult(MatchingCriterion criterion, CriterionStatus status, Integer score)
    implements ValueObject {

  public CriterionResult {
    Objects.requireNonNull(criterion, "criterion");
    Objects.requireNonNull(status, "status");
    if ((status == CriterionStatus.SCORED) != (score != null)) {
      throw new IllegalArgumentException("a score is set exactly when the status is SCORED");
    }
    if (score != null && (score < 0 || score > 100)) {
      throw new IllegalArgumentException("score must be 0..100, was " + score);
    }
  }

  public static CriterionResult scored(MatchingCriterion criterion, int score) {
    return new CriterionResult(criterion, CriterionStatus.SCORED, score);
  }

  public static CriterionResult of(MatchingCriterion criterion, CriterionStatus status) {
    return new CriterionResult(criterion, status, null);
  }
}
