package org.jobsite.activitytracking.contracts.api;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * One retention purge run.
 *
 * @param runId run id
 * @param startedAt start time
 * @param finishedAt end time
 * @param status run status
 * @param deletedCounts deleted records per activity type
 * @param totalDeleted total deleted records
 */
public record PurgeRunView(
    UUID runId,
    Instant startedAt,
    Instant finishedAt,
    String status,
    Map<String, Long> deletedCounts,
    long totalDeleted) {}
