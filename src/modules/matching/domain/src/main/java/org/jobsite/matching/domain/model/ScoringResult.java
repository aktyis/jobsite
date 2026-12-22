package org.jobsite.matching.domain.model;

import java.util.Objects;
import org.jobsite.buildingblocks.domain.ValueObject;

/** Output of the scoring service. */
public record ScoringResult(MatchScore score, FitInsight insight, ComputationStamp stamp)
    implements ValueObject {

  public ScoringResult {
    Objects.requireNonNull(score, "score");
    Objects.requireNonNull(insight, "insight");
    Objects.requireNonNull(stamp, "stamp");
  }
}
