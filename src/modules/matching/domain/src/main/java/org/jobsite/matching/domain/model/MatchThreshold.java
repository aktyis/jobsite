package org.jobsite.matching.domain.model;

import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.domain.ValueObject;

/** Minimum overall score (0..100) for a match to count (INV-BC11-02). */
public record MatchThreshold(int value) implements ValueObject {

  public static final int MIN = 0;
  public static final int MAX = 100;

  public MatchThreshold {
    if (value < MIN || value > MAX) {
      throw new IllegalArgumentException("threshold must be 0..100, was " + value);
    }
  }

  public static Result<MatchThreshold> of(int value) {
    if (value < MIN || value > MAX) {
      return Result.failure(MatchingErrors.invalidThreshold());
    }
    return Result.success(new MatchThreshold(value));
  }

  /** The state a score of {@code overall} has against this threshold. */
  public MatchState stateFor(int overall) {
    return overall >= value ? MatchState.ABOVE_THRESHOLD : MatchState.BELOW_THRESHOLD;
  }
}
