package org.jobsite.matching.domain.model;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.domain.ValueObject;

/**
 * One weight per criterion (INV-BC11-01): all six present, each 0..1 with at most four decimals,
 * summing to exactly 1.0000.
 */
public final class MatchingWeights implements ValueObject {

  private static final int MAX_SCALE = 4;

  private final Map<MatchingCriterion, BigDecimal> values;

  private MatchingWeights(Map<MatchingCriterion, BigDecimal> values) {
    this.values = Collections.unmodifiableMap(values);
  }

  /** Validates and builds; every failure is {@code MATCHING_INVALID_WEIGHTS}. */
  public static Result<MatchingWeights> of(Map<MatchingCriterion, BigDecimal> input) {
    if (input == null) {
      return Result.failure(MatchingErrors.invalidWeights("weights are required"));
    }
    EnumMap<MatchingCriterion, BigDecimal> copy = new EnumMap<>(MatchingCriterion.class);
    BigDecimal sum = BigDecimal.ZERO;
    for (MatchingCriterion c : MatchingCriterion.values()) {
      BigDecimal w = input.get(c);
      if (w == null) {
        return Result.failure(MatchingErrors.invalidWeights("a weight is missing"));
      }
      if (w.signum() < 0 || w.compareTo(BigDecimal.ONE) > 0) {
        return Result.failure(MatchingErrors.invalidWeights("a weight is outside 0..1"));
      }
      if (w.stripTrailingZeros().scale() > MAX_SCALE) {
        return Result.failure(MatchingErrors.invalidWeights("a weight has more than 4 decimals"));
      }
      copy.put(c, w);
      sum = sum.add(w);
    }
    if (sum.compareTo(BigDecimal.ONE) != 0) {
      return Result.failure(MatchingErrors.invalidWeights("the weights must sum to 1.0000"));
    }
    return Result.success(new MatchingWeights(copy));
  }

  public BigDecimal weightOf(MatchingCriterion criterion) {
    return values.get(criterion);
  }

  public Map<MatchingCriterion, BigDecimal> values() {
    return values;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (!(o instanceof MatchingWeights other)) {
      return false;
    }
    for (MatchingCriterion c : MatchingCriterion.values()) {
      if (values.get(c).compareTo(other.values.get(c)) != 0) {
        return false;
      }
    }
    return true;
  }

  @Override
  public int hashCode() {
    int h = 17;
    for (MatchingCriterion c : MatchingCriterion.values()) {
      h = 31 * h + values.get(c).stripTrailingZeros().hashCode();
    }
    return h;
  }

  @Override
  public String toString() {
    return "MatchingWeights" + values;
  }
}
