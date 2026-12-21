package org.jobsite.employer.infrastructure.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** {@code jobsite.employer.*} (package §13). */
@ConfigurationProperties("jobsite.employer")
public record EmployerProperties(
    Verification verification, Duration signedUrlTtl, String contactUrl, String recoveryUrl) {

  public EmployerProperties {
    verification =
        verification == null ? new Verification(null, null, null, null, 0, 0) : verification;
    signedUrlTtl = signedUrlTtl == null ? Duration.ofMinutes(5) : signedUrlTtl;
  }

  /** The automatic check and the reconciler. */
  public record Verification(
      Duration autoCheckDelay,
      Duration reconcileInterval,
      Duration registryTimeout,
      Duration claimLease,
      int autoCheckBatch,
      int registryThreads) {

    public Verification {
      autoCheckDelay = autoCheckDelay == null ? Duration.ofSeconds(30) : autoCheckDelay;
      reconcileInterval = reconcileInterval == null ? Duration.ofMinutes(5) : reconcileInterval;
      registryTimeout = registryTimeout == null ? Duration.ofSeconds(3) : registryTimeout;
      claimLease = claimLease == null ? Duration.ofSeconds(60) : claimLease;
      autoCheckBatch = autoCheckBatch <= 0 ? 20 : autoCheckBatch;
      registryThreads = registryThreads <= 0 ? 6 : registryThreads;
    }
  }
}
