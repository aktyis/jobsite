package org.jobsite.matching.domain.model;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.domain.ValueObject;

/**
 * One weight per criterion (INV-BC11-01): all six present, each 0..1 with at most four decimals,
 * summing to exactly 1.0000.
 */
public record MatchingWeights(Map<MatchingCriterion, BigDecimal> values) implements ValueObject {

  private static final int MAX_SCALE = 4;

  /** Rejects an invalid set: use {@link #of} to get a {@code Result} instead. */
  public MatchingWeights {
    Error problem = problem(values);
    if (problem != null) {
      throw new IllegalArgumentException(problem.message());
    }
    values = Collections.unmodifiableMap(new EnumMap<>(values));
  }

  /** Validates and builds; every failure is {@code MATCHING_INVALID_WEIGHTS}. */
  public static Result<MatchingWeights> of(Map<MatchingCriterion, BigDecimal> input) {
    Error problem = problem(input);
    return problem == null ? Result.success(new MatchingWeights(input)) : Result.failure(problem);
  }

  private static Error problem(Map<MatchingCriterion, BigDecimal> input) {
    if (input == null) {
      return MatchingErrors.invalidWeights("weights are required");
    }
    BigDecimal sum = BigDecimal.ZERO;
    for (MatchingCriterion c : MatchingCriterion.values()) {
      BigDecimal w = input.get(c);
      if (w == null) {
        return MatchingErrors.invalidWeights("a weight is missing");
      }
      if (w.signum() < 0 || w.compareTo(BigDecimal.ONE) > 0) {
        return MatchingErrors.invalidWeights("a weight is outside 0..1");
      }
      if (w.stripTrailingZeros().scale() > MAX_SCALE) {
        return MatchingErrors.invalidWeights("a weight has more than 4 decimals");
      }
      sum = sum.add(w);
    }
    if (sum.compareTo(BigDecimal.ONE) != 0) {
      return MatchingErrors.invalidWeights("the weights must sum to 1.0000");
    }
    return null;
  }

  public BigDecimal weightOf(MatchingCriterion criterion) {
    return values.get(criterion);
  }

  /** Equal when every criterion has the same numeric weight (1.0 equals 1.00). */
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
