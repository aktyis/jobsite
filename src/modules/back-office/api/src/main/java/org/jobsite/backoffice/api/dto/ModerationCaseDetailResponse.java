package org.jobsite.backoffice.api.dto;

import java.time.Instant;
import java.util.UUID;

/** One moderation case. */
public record ModerationCaseDetailResponse(
    UUID id,
    String decision,
    String reasonCode,
    String reason,
    String outcome,
    String ownerErrorCode,
    Instant decidedAt) {}
