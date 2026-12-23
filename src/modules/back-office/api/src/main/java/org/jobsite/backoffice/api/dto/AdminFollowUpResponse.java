package org.jobsite.backoffice.api.dto;

import java.time.Instant;
import java.util.UUID;

/** A follow-up of an identity-access step. */
public record AdminFollowUpResponse(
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
