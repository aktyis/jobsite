package org.jobsite.content.infrastructure.config;

import java.net.URI;
import java.time.Duration;
import java.util.Set;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.unit.DataSize;

/**
 * {@code jobsite.content.*} (slice plan rule 7, trace TS-14).
 *
 * @param publicBaseUrl front-end base of article URLs
 * @param cacheTtl freshness of cached CMS reads (default 60 s)
 * @param cacheMaxStale serve-stale limit while the CMS is down (default 24 h)
 * @param featuredJobs featured job settings
 * @param embedAllowedHosts embed hosts (default www.youtube.com, www.youtube-nocookie.com)
 * @param cms headless CMS connection
 * @param cacheMaxSize memory bound of the content cache (approximate, default 64 MB)
 */
@ConfigurationProperties("jobsite.content")
public record ContentProperties(
    URI publicBaseUrl,
    Duration cacheTtl,
    Duration cacheMaxStale,
    FeaturedJobs featuredJobs,
    Set<String> embedAllowedHosts,
    Cms cms,
    DataSize cacheMaxSize) {

  public ContentProperties {
    cacheMaxSize = cacheMaxSize == null ? DataSize.ofMegabytes(64) : cacheMaxSize;
    publicBaseUrl = publicBaseUrl == null ? URI.create("http://localhost:8080") : publicBaseUrl;
    cacheTtl = cacheTtl == null ? Duration.ofSeconds(60) : cacheTtl;
    cacheMaxStale = cacheMaxStale == null ? Duration.ofHours(24) : cacheMaxStale;
    featuredJobs = featuredJobs == null ? new FeaturedJobs(null) : featuredJobs;
    embedAllowedHosts =
        embedAllowedHosts == null || embedAllowedHosts.isEmpty()
            ? Set.of("www.youtube.com", "www.youtube-nocookie.com")
            : Set.copyOf(embedAllowedHosts);
    cms = cms == null ? new Cms(null, null, null, null, null) : cms;
  }

  /**
   * Featured jobs.
   *
   * @param max maximum featured job IDs (default 20)
   */
  public record FeaturedJobs(Integer max) {

    public FeaturedJobs {
      max = max == null ? 20 : max;
    }
  }

  /**
   * Headless CMS connection.
   *
   * @param baseUrl CMS base URL ({@code content-reader=cms})
   * @param apiToken CMS API token (Bearer)
   * @param webhookSecret shared secret of the eviction webhook (blank = webhook refused)
   * @param connectTimeout connect timeout (default 2 s)
   * @param readTimeout read timeout (default 3 s)
   */
  public record Cms(
      String baseUrl,
      String apiToken,
      String webhookSecret,
      Duration connectTimeout,
      Duration readTimeout) {

    public Cms {
      connectTimeout = connectTimeout == null ? Duration.ofSeconds(2) : connectTimeout;
      readTimeout = readTimeout == null ? Duration.ofSeconds(3) : readTimeout;
    }

    @Override
    public String toString() {
      return "Cms[baseUrl=" + baseUrl + ", connectTimeout=" + connectTimeout + "]";
    }
  }
}
