package org.jobsite.backoffice.api.dto;

import java.time.Instant;
import java.util.UUID;

/** One purge run. */
public record PurgeRunResponse(
    UUID runId, Instant startedAt, Instant finishedAt, String status, long count) {}
