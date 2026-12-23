package org.jobsite.jobdiscovery.application;

import java.time.Duration;
import java.util.Objects;

/**
 * Tunable values of the module (trace TS-2). The 800 ms / 500 ms call budgets are adapter
 * properties, not part of the application layer.
 *
 * @param topN how many hits a seeker's RELEVANCE_OR_MATCH search ranks by match percentage
 * @param maxPageSize largest allowed page size
 * @param filterCacheTtl how long the BC-02 filter lists are cached
 * @param maxAlertsPerJob cap of alerts emitted for one published job
 */
public record JobDiscoverySettings(
    int topN, int maxPageSize, Duration filterCacheTtl, int maxAlertsPerJob) {

  public JobDiscoverySettings {
    if (topN < 1) {
      throw new IllegalArgumentException("topN must be >= 1");
    }
    if (maxPageSize < 1) {
      throw new IllegalArgumentException("maxPageSize must be >= 1");
    }
    Objects.requireNonNull(filterCacheTtl, "filterCacheTtl");
    if (maxAlertsPerJob < 1) {
      throw new IllegalArgumentException("maxAlertsPerJob must be >= 1");
    }
  }

  /** 200 hits, page size 50, 15 minutes, 1000 alerts per job. */
  public static JobDiscoverySettings defaults() {
    return new JobDiscoverySettings(200, 50, Duration.ofMinutes(15), 1000);
  }
}
