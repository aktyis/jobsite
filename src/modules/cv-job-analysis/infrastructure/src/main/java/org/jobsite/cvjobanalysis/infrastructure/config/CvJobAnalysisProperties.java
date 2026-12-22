package org.jobsite.cvjobanalysis.infrastructure.config;

import java.time.Duration;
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
    query = query == null ? new Query(null, null) : query;
  }

  /** The worker that drains the re-normalization queue. */
  public record Renormalization(Boolean enabled, int batch, Duration delay) {
    public Renormalization {
      enabled = enabled == null || enabled;
      batch = batch <= 0 ? 50 : batch;
      delay = delay == null ? Duration.ofMinutes(1) : delay;
    }
  }

  /** Time slices of the query expansion; the budget is the caller's (BC-12 uses 500 ms). */
  public record Query(Duration translatorTimeout, Duration budget) {
    public Query {
      translatorTimeout = translatorTimeout == null ? Duration.ofMillis(200) : translatorTimeout;
      budget = budget == null ? Duration.ofMillis(500) : budget;
    }
  }
}
