package org.jobsite.partnerintegration.application;

import java.time.Duration;
import java.util.Objects;

/**
 * Tunables of BC-08 (slice plan rule 10): {@code stuck-after}, and the file limits {@code
 * max-bytes} and {@code max-rows} (BC08-Q12).
 */
public record PartnerIntegrationSettings(Duration stuckAfter, long maxBytes, int maxRows) {

  public PartnerIntegrationSettings {
    Objects.requireNonNull(stuckAfter, "stuckAfter");
    if (stuckAfter.isNegative() || stuckAfter.isZero()) {
      throw new IllegalArgumentException("stuckAfter must be positive");
    }
    if (maxBytes < 1 || maxRows < 1) {
      throw new IllegalArgumentException("file limits must be positive");
    }
  }

  /** 30 minutes, 10 MiB, 5000 rows. */
  public static PartnerIntegrationSettings defaults() {
    return new PartnerIntegrationSettings(Duration.ofMinutes(30), 10_485_760L, 5000);
  }
}
