package org.jobsite.matching.domain.model;

import java.time.Instant;
import java.util.UUID;

/** One row of the background work queue. */
public record RecalculationTask(
    long id,
    TaskType type,
    UUID targetId,
    TaskStatus status,
    int attempts,
    Instant availableAt,
    Instant createdAt,
    String lastError,
    Instant claimedUntil) {}
