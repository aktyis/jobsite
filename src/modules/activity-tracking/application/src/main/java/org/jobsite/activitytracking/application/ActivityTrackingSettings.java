package org.jobsite.activitytracking.application;

import java.util.Objects;
import org.jobsite.activitytracking.domain.policy.RetentionPolicy;
import org.jobsite.activitytracking.domain.policy.SignalWeightingPolicy;

/** Configuration the application layer needs (slice plan rule 12; seam TS-2). */
public record ActivityTrackingSettings(
    SignalWeightingPolicy weights, RetentionPolicy retention, int purgeBatchSize) {

  public static final int DEFAULT_PURGE_BATCH_SIZE = 5000;

  public ActivityTrackingSettings {
    Objects.requireNonNull(weights, "weights");
    Objects.requireNonNull(retention, "retention");
    if (purgeBatchSize < 1) {
      throw new IllegalArgumentException("purgeBatchSize must be >= 1, was " + purgeBatchSize);
    }
  }

  /** Default weights, 365 days retention, batches of 5000. */
  public static ActivityTrackingSettings defaults() {
    return new ActivityTrackingSettings(
        SignalWeightingPolicy.defaults(), RetentionPolicy.defaults(), DEFAULT_PURGE_BATCH_SIZE);
  }
}
