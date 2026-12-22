package org.jobsite.matching.infrastructure.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** {@code jobsite.matching.*} (slice plan rule 15; property names are a contract with the ITs). */
@ConfigurationProperties("jobsite.matching")
public record MatchingProperties(
    String defaultVisibility,
    Integer recalculationChunkSize,
    Worker worker,
    String weeklyCron,
    String weeklyZone,
    Integer weeklyBatch) {

  public MatchingProperties {
    defaultVisibility = defaultVisibility == null ? "PUBLIC" : defaultVisibility.strip();
    if (!"PUBLIC".equalsIgnoreCase(defaultVisibility)
        && !"PRIVATE".equalsIgnoreCase(defaultVisibility)) {
      // fails closed: a typo must not make new seekers visible to employers
      throw new IllegalArgumentException(
          "jobsite.matching.default-visibility must be PUBLIC or PRIVATE");
    }
    recalculationChunkSize = recalculationChunkSize == null ? 200 : recalculationChunkSize;
    worker = worker == null ? new Worker(null, null, null, null) : worker;
    weeklyCron = weeklyCron == null ? "0 0 6 * * MON" : weeklyCron;
    weeklyZone = weeklyZone == null ? "Asia/Hebron" : weeklyZone;
    weeklyBatch = weeklyBatch == null ? 200 : weeklyBatch;
  }

  /** Visible to employers by default when the seeker has not chosen. */
  public boolean defaultVisible() {
    return !"PRIVATE".equalsIgnoreCase(defaultVisibility);
  }

  /** The worker that drains the recalculation queue. */
  public record Worker(
      Boolean enabled, Duration pollInterval, Duration lease, Integer maxAttempts) {
    public Worker {
      enabled = enabled == null || enabled;
      pollInterval = pollInterval == null ? Duration.ofMillis(200) : pollInterval;
      lease = lease == null ? Duration.ofMinutes(2) : lease;
      maxAttempts = maxAttempts == null ? 5 : maxAttempts;
    }
  }
}
