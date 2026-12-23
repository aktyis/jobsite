package org.jobsite.jobdiscovery.infrastructure.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * {@code jobsite.job-discovery.*} (trace TS-15: the property names are a contract with the ITs).
 * The OpenSearch URL is the kernel-level {@code jobsite.opensearch.url}.
 */
@ConfigurationProperties("jobsite.job-discovery")
public record JobDiscoveryProperties(
    Search search,
    FilterCache filterCache,
    Alerts alerts,
    Budget matching,
    Budget queryUnderstanding,
    OpenSearch opensearch,
    Reconciler indexReconciler) {

  public JobDiscoveryProperties {
    search = search == null ? new Search(null, null) : search;
    filterCache = filterCache == null ? new FilterCache(null) : filterCache;
    alerts = alerts == null ? new Alerts(null) : alerts;
    matching = matching == null ? new Budget(Duration.ofMillis(800)) : matching;
    queryUnderstanding =
        queryUnderstanding == null ? new Budget(Duration.ofMillis(500)) : queryUnderstanding;
    opensearch = opensearch == null ? new OpenSearch(null, null, null) : opensearch;
    indexReconciler = indexReconciler == null ? new Reconciler(null, null) : indexReconciler;
  }

  /** Search paging limits. */
  public record Search(Integer topN, Integer maxPageSize) {
    public Search {
      topN = topN == null ? 200 : topN;
      maxPageSize = maxPageSize == null ? 50 : maxPageSize;
    }
  }

  /** Cache of the BC-02 filter lists. */
  public record FilterCache(Duration ttl) {
    public FilterCache {
      ttl = ttl == null ? Duration.ofMinutes(15) : ttl;
    }
  }

  /** Saved-search alert limits. */
  public record Alerts(Integer maxPerJob) {
    public Alerts {
      maxPerJob = maxPerJob == null ? 1000 : maxPerJob;
    }
  }

  /** Time budget of a synchronous upstream call. */
  public record Budget(Duration timeout) {
    public Budget {
      timeout = timeout == null ? Duration.ofSeconds(1) : timeout;
    }
  }

  /** OpenSearch connection behaviour. */
  public record OpenSearch(Boolean initFatal, Duration requestTimeout, Duration searchTimeout) {
    public OpenSearch {
      initFatal = initFatal != null && initFatal;
      requestTimeout = requestTimeout == null ? Duration.ofSeconds(10) : requestTimeout;
      searchTimeout = searchTimeout == null ? Duration.ofSeconds(3) : searchTimeout;
    }
  }

  /** Repair of the percolator index. */
  public record Reconciler(Boolean enabled, Duration interval) {
    public Reconciler {
      enabled = enabled == null || enabled;
      interval = interval == null ? Duration.ofMinutes(10) : interval;
    }
  }
}
