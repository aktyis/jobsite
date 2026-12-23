package org.jobsite.backoffice.application.query;

import java.time.Instant;
import java.util.UUID;

/** A follow-up; error code only. */
public record AdminFollowUpView(
    UUID id,
    UUID correlationId,
    String action,
    UUID targetUserAccountId,
    UUID adminId,
    String status,
    int attempts,
    Instant nextAttemptAt,
    String lastErrorCode,
    Instant createdAt) {}
