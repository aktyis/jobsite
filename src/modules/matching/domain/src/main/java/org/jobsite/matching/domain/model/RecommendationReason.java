package org.jobsite.matching.domain.model;

import java.util.List;
import java.util.Objects;
import org.jobsite.buildingblocks.domain.ValueObject;

/** Why a job was recommended and which criteria weighed most (up to three). */
public record RecommendationReason(ReasonType type, List<MatchingCriterion> topCriteria)
    implements ValueObject {

  public RecommendationReason {
    Objects.requireNonNull(type, "type");
    topCriteria = List.copyOf(Objects.requireNonNull(topCriteria, "topCriteria"));
  }
}
