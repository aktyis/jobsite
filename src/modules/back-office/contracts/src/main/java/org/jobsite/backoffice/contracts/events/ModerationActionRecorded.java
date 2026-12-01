package org.jobsite.backoffice.contracts.events;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.buildingblocks.contracts.IntegrationEventType;
import org.jobsite.buildingblocks.sharedkernel.AdminId;

/**
 * Event Map #38 ModerationActionRecorded.
 *
 * <p>Published for every {@code AdminAuditEntry} (BC-14 §8.1): routed admin command steps, system
 * setting updates, owner-event audits (#18) and report downloads. Partition key = {@code
 * auditEntryId}. {@code auditEntryId} and {@code outcome} are version 1 fields (G-XQ-08).
 *
 * @param auditEntryId the audit entry (aggregate id)
 * @param adminId the acting staff member ({@code AdminId.forUserAccount}, G-XQ-12)
 * @param action {@code AdminAction} name, e.g. {@code SUSPEND_JOB_POSTING}
 * @param targetType {@code AuditTargetType} name, e.g. {@code JOB_POSTING}
 * @param targetId UUID string, setting key or policy version
 * @param reason admin free text about the action, may be {@code null}; never contact data
 * @param outcome {@code ACCEPTED} or {@code REJECTED}
 * @param at when the action was recorded
 */
@IntegrationEventType(
    name = "ModerationActionRecorded",
    version = 1,
    aggregateType = "AdminAuditEntry")
public record ModerationActionRecorded(
    UUID auditEntryId,
    AdminId adminId,
    String action,
    String targetType,
    String targetId,
    String reason,
    String outcome,
    Instant at)
    implements IntegrationEvent {

  /** Rejects missing required fields; {@code reason} is optional. */
  public ModerationActionRecorded {
    Objects.requireNonNull(auditEntryId, "auditEntryId");
    Objects.requireNonNull(adminId, "adminId");
    Objects.requireNonNull(action, "action");
    Objects.requireNonNull(targetType, "targetType");
    Objects.requireNonNull(targetId, "targetId");
    Objects.requireNonNull(outcome, "outcome");
    Objects.requireNonNull(at, "at");
  }

  @Override
  public String aggregateId() {
    return auditEntryId.toString();
  }
}
