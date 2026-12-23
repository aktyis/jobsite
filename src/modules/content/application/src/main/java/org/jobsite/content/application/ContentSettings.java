package org.jobsite.content.application;

import java.net.URI;
import java.time.Duration;
import java.util.Objects;
import java.util.Set;

/**
 * {@code jobsite.content.*} values the handlers need (slice plan rule 7, trace TS-2).
 *
 * @param publicBaseUrl front-end base of article URLs
 * @param cacheTtl freshness of cached CMS reads (default 60 s)
 * @param cacheMaxStale how long a cached value may be served while the CMS is down (default 24 h)
 * @param featuredJobsMax maximum featured job IDs (default 20)
 * @param embedAllowedHosts hosts allowed for embeds
 */
public record ContentSettings(
    URI publicBaseUrl,
    Duration cacheTtl,
    Duration cacheMaxStale,
    int featuredJobsMax,
    Set<String> embedAllowedHosts) {

  /** Requires the URL and durations; copies the hosts. */
  public ContentSettings {
    Objects.requireNonNull(publicBaseUrl, "publicBaseUrl");
    Objects.requireNonNull(cacheTtl, "cacheTtl");
    Objects.requireNonNull(cacheMaxStale, "cacheMaxStale");
    embedAllowedHosts = embedAllowedHosts == null ? Set.of() : Set.copyOf(embedAllowedHosts);
  }
}
