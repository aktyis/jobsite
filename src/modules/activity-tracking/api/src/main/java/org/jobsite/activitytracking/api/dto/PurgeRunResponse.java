package org.jobsite.activitytracking.api.dto;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/** One purge run; {@code status} is RUNNING, COMPLETED or FAILED. */
public record PurgeRunResponse(
    UUID runId,
    Instant startedAt,
    Instant finishedAt,
    String status,
    Map<String, Long> deletedCounts,
    long totalDeleted) {}
