package org.jobsite.backoffice.api.dto;

import java.time.Instant;
import java.util.UUID;

/** One row of the verification queue. */
public record VerificationQueueItemResponse(
    UUID employerId,
    String reason,
    String state,
    Instant enqueuedAt,
    UUID lastOfficerId,
    Instant lastActionAt) {}
