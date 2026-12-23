package org.jobsite.backoffice.api.dto;

import java.time.Instant;
import java.util.UUID;

/** One audit entry; no personal data of the target. */
public record AuditEntryResponse(
    UUID id,
    UUID adminId,
    String action,
    String targetType,
    String targetId,
    String reason,
    String before,
    String after,
    String outcome,
    String ownerErrorCode,
    String source,
    UUID correlationId,
    Instant at) {}
