package org.jobsite.applicationtracking.infrastructure.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * {@code jobsite.application-tracking.*} (slice plan rule 14; the names are a contract with the
 * integration tests): {@code closure.enabled}, {@code closure.delay}, {@code closure.batch}, {@code
 * resume-link-ttl}.
 */
@ConfigurationProperties("jobsite.application-tracking")
public record ApplicationTrackingProperties(Closure closure, Duration resumeLinkTtl) {

  public ApplicationTrackingProperties {
    closure = closure == null ? new Closure(null, null, null) : closure;
    resumeLinkTtl = resumeLinkTtl == null ? Duration.ofMinutes(5) : resumeLinkTtl;
  }

  /** The closure worker. */
  public record Closure(Boolean enabled, Duration delay, Integer batch) {
    public Closure {
      enabled = enabled == null || enabled;
      delay = delay == null ? Duration.ofSeconds(1) : delay;
      batch = batch == null ? 100 : batch;
    }
  }
}
