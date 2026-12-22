package org.jobsite.partnerintegration.application.query;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** An import run with its counts and row errors (US-51, AC-BC08-10). */
public record ImportRunView(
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
    List<RowErrorView> rowErrors) {}
