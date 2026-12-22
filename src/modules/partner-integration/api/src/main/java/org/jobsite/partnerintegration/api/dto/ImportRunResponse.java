package org.jobsite.partnerintegration.api.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** GET /partners/{id}/imports/{runId}. */
public record ImportRunResponse(
    UUID importRunId,
    String status,
    boolean ignoreUnchangedHash,
    int totalRows,
    int accepted,
    int rejected,
    int unchanged,
    Instant queuedAt,
    Instant startedAt,
    Instant finishedAt,
    List<RowErrorResponse> rowErrors) {}
