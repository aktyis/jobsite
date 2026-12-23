package org.jobsite.applicationtracking.application;

import java.time.Duration;
import java.util.Objects;

/** Tunables that are not part of the frozen dependency record (properties of the module). */
public record ApplicationTrackingSettings(Duration resumeLinkTtl, int closureBatch) {

  /** The package defaults: a 5 minute CV link, 100 applications per closure batch. */
  public static final ApplicationTrackingSettings DEFAULT =
      new ApplicationTrackingSettings(Duration.ofMinutes(5), 100);

  public ApplicationTrackingSettings {
    Objects.requireNonNull(resumeLinkTtl, "resumeLinkTtl");
    if (resumeLinkTtl.isZero() || resumeLinkTtl.isNegative()) {
      throw new IllegalArgumentException("resumeLinkTtl must be positive");
    }
    if (closureBatch < 1) {
      throw new IllegalArgumentException("closureBatch must be >= 1, was " + closureBatch);
    }
  }
}
