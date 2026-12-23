package org.jobsite.backoffice.application.query;

import java.time.Instant;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.AdminId;

/** One audit entry for the admin UI. */
public record AuditEntryView(
    UUID id,
    AdminId adminId,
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
