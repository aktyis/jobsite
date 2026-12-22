package org.jobsite.matching.domain.model;

/** Coarse fit label derived from the overall score and the threshold. */
public enum OverallFit {
  STRONG,
  GOOD,
  PARTIAL;

  /** The overall score from which a match is STRONG (never below the threshold). */
  public static final int STRONG_FLOOR = 80;

  /** STRONG from {@code max(80, threshold)}, GOOD from the threshold, else PARTIAL. */
  public static OverallFit of(int overall, int threshold) {
    if (overall >= Math.max(STRONG_FLOOR, threshold)) {
      return STRONG;
    }
    return overall >= threshold ? GOOD : PARTIAL;
  }
}
