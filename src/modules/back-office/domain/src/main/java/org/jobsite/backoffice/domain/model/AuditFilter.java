package org.jobsite.backoffice.domain.model;

import java.time.Instant;
import org.jobsite.buildingblocks.sharedkernel.AdminId;

/** Filter of the audit search; every part optional, {@code from} and {@code to} inclusive. */
public record AuditFilter(
    AdminId adminId,
    AdminAction action,
    AuditTargetType targetType,
    String targetId,
    Instant from,
    Instant to) {}
