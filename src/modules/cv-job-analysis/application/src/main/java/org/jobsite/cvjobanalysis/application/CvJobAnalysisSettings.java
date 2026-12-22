package org.jobsite.cvjobanalysis.application;

/** Tunables of the application layer. */
public record CvJobAnalysisSettings(int renormalizationBatch) {

  public static final int DEFAULT_BATCH = 50;

  public CvJobAnalysisSettings {
    if (renormalizationBatch < 1) {
      throw new IllegalArgumentException("renormalizationBatch must be >= 1");
    }
  }

  public static CvJobAnalysisSettings defaults() {
    return new CvJobAnalysisSettings(DEFAULT_BATCH);
  }
}
