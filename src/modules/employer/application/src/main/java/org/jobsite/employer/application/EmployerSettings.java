package org.jobsite.employer.application;

import java.time.Duration;
import java.util.Objects;

/**
 * Tunables of BC-05 (package §9.2, §11, Q-BC05-P03): registry timeout per check, worker batch size,
 * worker lease and signed URL lifetime.
 */
public record EmployerSettings(
    Duration registryTimeout, int autoCheckBatch, Duration claimLease, Duration signedUrlTtl) {

  public EmployerSettings {
    Objects.requireNonNull(registryTimeout, "registryTimeout");
    Objects.requireNonNull(claimLease, "claimLease");
    Objects.requireNonNull(signedUrlTtl, "signedUrlTtl");
    if (autoCheckBatch < 1) {
      throw new IllegalArgumentException("autoCheckBatch must be >= 1");
    }
  }

  /** 3 s registry timeout, batch 20, 60 s lease, 5 min signed URLs. */
  public static EmployerSettings defaults() {
    return new EmployerSettings(
        Duration.ofSeconds(3), 20, Duration.ofSeconds(60), Duration.ofMinutes(5));
  }
}
