package org.jobsite.backoffice.domain.model;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.jobsite.backoffice.domain.event.AdminActionAudited;
import org.jobsite.buildingblocks.domain.AggregateRoot;
import org.jobsite.buildingblocks.sharedkernel.AdminId;

/**
 * One immutable audit entry (INV-BC14-01, 02). The only way to create one is {@link #record}; there
 * is no mutator, no API to edit and the table rejects UPDATE and DELETE.
 */
public final class AdminAuditEntry extends AggregateRoot<AdminAuditEntryId> {

  private final AdminId adminId;
  private final AdminAction action;
  private final AuditTargetType targetType;
  private final String targetId;
  private final String reason;
  private final String before;
  private final String after;
  private final ActionOutcome outcome;
  private final String ownerErrorCode;
  private final AuditSource source;
  private final UUID correlationId;
  private final Instant at;

  private AdminAuditEntry(
      AdminAuditEntryId id,
      AdminId adminId,
      AdminAction action,
      AuditTargetType targetType,
      String targetId,
      String reason,
      String before,
      String after,
      ActionOutcome outcome,
      String ownerErrorCode,
      AuditSource source,
      UUID correlationId,
      Instant at,
      long version) {
    super(id, version);
    this.adminId = Objects.requireNonNull(adminId, "adminId");
    this.action = Objects.requireNonNull(action, "action");
    this.targetType = Objects.requireNonNull(targetType, "targetType");
    this.targetId = Objects.requireNonNull(targetId, "targetId");
    this.reason = reason;
    this.before = before;
    this.after = after;
    this.outcome = Objects.requireNonNull(outcome, "outcome");
    this.ownerErrorCode = ownerErrorCode;
    this.source = Objects.requireNonNull(source, "source");
    this.correlationId = Objects.requireNonNull(correlationId, "correlationId");
    this.at = Objects.requireNonNull(at, "at");
  }

  /** The only factory; raises {@link AdminActionAudited}. */
  public static AdminAuditEntry record(
      AdminAuditEntryId id,
      AdminId admin,
      AdminAction action,
      AuditTargetType type,
      String targetId,
      String reason,
      String before,
      String after,
      ActionOutcome outcome,
      String ownerErrorCode,
      AuditSource source,
      UUID correlationId,
      Instant at) {
    boolean hasCode = ownerErrorCode != null && !ownerErrorCode.isBlank();
    if (outcome == ActionOutcome.REJECTED && !hasCode) {
      throw new IllegalArgumentException("a REJECTED entry needs the owner error code");
    }
    if (outcome == ActionOutcome.ACCEPTED && ownerErrorCode != null) {
      throw new IllegalArgumentException("an ACCEPTED entry has no owner error code");
    }
    AdminAuditEntry entry =
        new AdminAuditEntry(
            id,
            admin,
            action,
            type,
            targetId,
            reason,
            before,
            after,
            outcome,
            ownerErrorCode,
            source,
            correlationId,
            at,
            0L);
    entry.raise(new AdminActionAudited(id.value(), at));
    return entry;
  }

  /** Rebuilds a stored entry (repositories only); raises nothing and does not re-validate. */
  public static AdminAuditEntry rehydrate(
      AdminAuditEntryId id,
      AdminId admin,
      AdminAction action,
      AuditTargetType type,
      String targetId,
      String reason,
      String before,
      String after,
      ActionOutcome outcome,
      String ownerErrorCode,
      AuditSource source,
      UUID correlationId,
      Instant at,
      long version) {
    return new AdminAuditEntry(
        id,
        admin,
        action,
        type,
        targetId,
        reason,
        before,
        after,
        outcome,
        ownerErrorCode,
        source,
        correlationId,
        at,
        version);
  }

  public AdminId adminId() {
    return adminId;
  }

  public AdminAction action() {
    return action;
  }

  public AuditTargetType targetType() {
    return targetType;
  }

  public String targetId() {
    return targetId;
  }

  public String reason() {
    return reason;
  }

  public String before() {
    return before;
  }

  public String after() {
    return after;
  }

  public ActionOutcome outcome() {
    return outcome;
  }

  public String ownerErrorCode() {
    return ownerErrorCode;
  }

  public AuditSource source() {
    return source;
  }

  public UUID correlationId() {
    return correlationId;
  }

  public Instant at() {
    return at;
  }
}
