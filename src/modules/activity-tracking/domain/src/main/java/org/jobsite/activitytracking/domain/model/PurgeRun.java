package org.jobsite.activitytracking.domain.model;

import java.time.Instant;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/** One run of the retention purge (INV-BC10-08). Immutable; each step returns a new instance. */
public record PurgeRun(
    UUID runId,
    Instant startedAt,
    Instant finishedAt,
    Map<ActivityType, Long> deletedCounts,
    PurgeRunStatus status,
    String error) {

  public static final int MAX_ERROR_LENGTH = 1000;

  public PurgeRun {
    Objects.requireNonNull(runId, "runId");
    Objects.requireNonNull(startedAt, "startedAt");
    Objects.requireNonNull(status, "status");
    deletedCounts =
        deletedCounts == null || deletedCounts.isEmpty()
            ? Map.of()
            : Map.copyOf(new EnumMap<>(deletedCounts));
  }

  /** A run that has just started. */
  public static PurgeRun start(UUID runId, Instant at) {
    return new PurgeRun(runId, at, null, Map.of(), PurgeRunStatus.RUNNING, null);
  }

  /** The run finished with the per-type counts of deleted records. */
  public PurgeRun complete(Instant at, Map<ActivityType, Long> counts) {
    return new PurgeRun(runId, startedAt, at, counts, PurgeRunStatus.COMPLETED, null);
  }

  /** The run failed; the error text is cut to {@value #MAX_ERROR_LENGTH} characters. */
  public PurgeRun fail(Instant at, Map<ActivityType, Long> counts, String reason) {
    String text = reason == null || reason.isBlank() ? ActivityTrackingErrors.PURGE_FAILED : reason;
    if (text.length() > MAX_ERROR_LENGTH) {
      text = text.substring(0, MAX_ERROR_LENGTH);
    }
    return new PurgeRun(runId, startedAt, at, counts, PurgeRunStatus.FAILED, text);
  }

  /** Total records deleted over all types. */
  public long totalDeleted() {
    return deletedCounts.values().stream().mapToLong(Long::longValue).sum();
  }
}
