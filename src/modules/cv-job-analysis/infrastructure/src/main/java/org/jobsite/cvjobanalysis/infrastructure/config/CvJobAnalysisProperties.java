package org.jobsite.cvjobanalysis.infrastructure.config;

import java.time.Duration;
import org.jobsite.cvjobanalysis.infrastructure.adapter.TimeBoundedTranslator;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** {@code jobsite.cv-job-analysis.*} (package section 13). */
@ConfigurationProperties("jobsite.cv-job-analysis")
public record CvJobAnalysisProperties(
    Integer lowConfidenceThresholdDefault, Renormalization renormalization, Query query) {

  public CvJobAnalysisProperties {
    lowConfidenceThresholdDefault =
        lowConfidenceThresholdDefault == null ? 70 : lowConfidenceThresholdDefault;
    renormalization =
        renormalization == null ? new Renormalization(null, 0, null) : renormalization;
    query = query == null ? new Query(null) : query;
  }

  /** The worker that drains the re-normalization queue. */
  public record Renormalization(Boolean enabled, int batch, Duration delay) {
    public Renormalization {
      enabled = enabled == null || enabled;
      batch = batch <= 0 ? 50 : batch;
      delay = delay == null ? Duration.ofMinutes(1) : delay;
    }
  }

  /** Time slice of the translator in the query expansion (the overall budget is the caller's). */
  public record Query(Duration translatorTimeout) {
    public Query {
      translatorTimeout =
          translatorTimeout == null ? TimeBoundedTranslator.DEFAULT_SLICE : translatorTimeout;
    }
  }
}
