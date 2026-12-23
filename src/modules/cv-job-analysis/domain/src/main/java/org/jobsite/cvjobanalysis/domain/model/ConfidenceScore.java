package org.jobsite.cvjobanalysis.domain.model;

import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.domain.ValueObject;

/** How sure the parser is about one field: an integer 0..100 (INV-BC09-05). */
public record ConfidenceScore(int value) implements ValueObject {

  public static final int MIN = 0;
  public static final int MAX = 100;

  public ConfidenceScore {
    if (value < MIN || value > MAX) {
      throw new IllegalArgumentException("confidence must be 0..100, was " + value);
    }
  }

  public static Result<ConfidenceScore> of(int value) {
    if (value < MIN || value > MAX) {
      return Result.failure(CvJobAnalysisErrors.invalidConfidence());
    }
    return Result.success(new ConfidenceScore(value));
  }

  /** True when this score is strictly below the threshold. */
  public boolean isBelow(int threshold) {
    return value < threshold;
  }
}
