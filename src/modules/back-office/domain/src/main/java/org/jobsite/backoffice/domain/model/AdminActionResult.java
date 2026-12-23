package org.jobsite.backoffice.domain.model;

import org.jobsite.buildingblocks.domain.ErrorKind;

/**
 * Result of one owner step: the audit entry that records it and the owner outcome. A rejected step
 * carries the owner's code and kind; {@code value} is the owner's value of an accepted step.
 */
public record AdminActionResult<T>(
    AdminAction action,
    String targetId,
    AdminAuditEntryId auditEntryId,
    ActionOutcome outcome,
    String ownerErrorCode,
    ErrorKind ownerErrorKind,
    T value) {}
