package org.jobsite.matching.domain.model;

import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;
import org.jobsite.buildingblocks.domain.ValueObject;

/** Overall 0..100 plus the result of every one of the six criteria. */
public record MatchScore(int overall, Map<MatchingCriterion, CriterionResult> breakdown)
    implements ValueObject {

  public MatchScore {
    if (overall < 0 || overall > 100) {
      throw new IllegalArgumentException("overall must be 0..100, was " + overall);
    }
    if (breakdown == null) {
      throw new IllegalArgumentException("breakdown is required");
    }
    EnumMap<MatchingCriterion, CriterionResult> copy = new EnumMap<>(MatchingCriterion.class);
    for (MatchingCriterion c : MatchingCriterion.values()) {
      CriterionResult r = breakdown.get(c);
      if (r == null || r.criterion() != c) {
        throw new IllegalArgumentException("breakdown must hold every criterion, missing " + c);
      }
      copy.put(c, r);
    }
    breakdown = Collections.unmodifiableMap(copy);
  }
}
