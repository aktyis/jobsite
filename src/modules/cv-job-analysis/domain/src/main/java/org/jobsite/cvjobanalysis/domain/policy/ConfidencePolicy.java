package org.jobsite.cvjobanalysis.domain.policy;

import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.domain.ValueObject;
import org.jobsite.cvjobanalysis.domain.model.ConfidenceScore;
import org.jobsite.cvjobanalysis.domain.model.CvJobAnalysisErrors;

/** The low-confidence threshold: a score strictly below it needs review (INV-BC09-02). */
public record ConfidencePolicy(int lowConfidenceThreshold) implements ValueObject {

  public static final int DEFAULT_THRESHOLD = 70;

  public ConfidencePolicy {
    if (lowConfidenceThreshold < 0 || lowConfidenceThreshold > 100) {
      throw new IllegalArgumentException("threshold must be 0..100");
    }
  }

  public static ConfidencePolicy defaultPolicy() {
    return new ConfidencePolicy(DEFAULT_THRESHOLD);
  }

  /** A threshold is an integer 0..100 (INV-BC09-03). */
  public static Result<ConfidencePolicy> of(int threshold) {
    if (threshold < 0 || threshold > 100) {
      return Result.failure(CvJobAnalysisErrors.invalidThreshold());
    }
    return Result.success(new ConfidencePolicy(threshold));
  }

  public boolean isLow(ConfidenceScore score) {
    return score.isBelow(lowConfidenceThreshold);
  }

  public boolean isLow(int score) {
    return score < lowConfidenceThreshold;
  }
}
