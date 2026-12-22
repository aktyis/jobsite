package org.jobsite.matching.application;

import java.time.Duration;
import java.util.Objects;

/**
 * Module settings (seam TS-2). {@code recalculationChunkSize} is the named multi-aggregate bound of
 * G-XQ-19 (at most 200 matches in one transaction).
 */
public record MatchingSettings(
    int recalculationChunkSize,
    boolean defaultVisible,
    int weeklyBatch,
    int workerMaxAttempts,
    Duration workerLease) {

  /** The hard upper bound of {@link #recalculationChunkSize()}. */
  public static final int MAX_CHUNK = 200;

  public MatchingSettings {
    if (recalculationChunkSize < 1 || recalculationChunkSize > MAX_CHUNK) {
      throw new IllegalArgumentException(
          "recalculationChunkSize must be 1.." + MAX_CHUNK + ", was " + recalculationChunkSize);
    }
    if (weeklyBatch < 1) {
      throw new IllegalArgumentException("weeklyBatch must be positive, was " + weeklyBatch);
    }
    if (workerMaxAttempts < 1) {
      throw new IllegalArgumentException(
          "workerMaxAttempts must be positive, was " + workerMaxAttempts);
    }
    Objects.requireNonNull(workerLease, "workerLease");
    if (workerLease.isZero() || workerLease.isNegative()) {
      throw new IllegalArgumentException("workerLease must be positive");
    }
  }

  public static MatchingSettings defaults() {
    return new MatchingSettings(MAX_CHUNK, true, 200, 5, Duration.ofMinutes(2));
  }
}
