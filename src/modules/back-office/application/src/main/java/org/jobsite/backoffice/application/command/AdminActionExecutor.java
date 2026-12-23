package org.jobsite.backoffice.application.command;

import java.lang.System.Logger.Level;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.jobsite.backoffice.contracts.events.ModerationActionRecorded;
import org.jobsite.backoffice.domain.model.ActionOutcome;
import org.jobsite.backoffice.domain.model.AdminAction;
import org.jobsite.backoffice.domain.model.AdminActionResult;
import org.jobsite.backoffice.domain.model.AdminAuditEntry;
import org.jobsite.backoffice.domain.model.AdminAuditEntryId;
import org.jobsite.backoffice.domain.model.AdminFollowUp;
import org.jobsite.backoffice.domain.model.AuditSource;
import org.jobsite.backoffice.domain.model.FollowUpStatus;
import org.jobsite.backoffice.domain.repository.AdminAuditEntryRepository;
import org.jobsite.backoffice.domain.repository.AdminFollowUpRepository;
import org.jobsite.buildingblocks.application.EventPublisher;
import org.jobsite.buildingblocks.domain.ErrorKind;
import org.jobsite.buildingblocks.domain.IdGenerator;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.AdminId;

/**
 * Runs one owner step and audits it (package 8, INV-BC14-01, 09). The owner is called first, then
 * the audit entry and #38 are written; a failure of that write is reported as {@link
 * AuditWriteFailedException} after one ERROR line (A46). Logs carry action, target and correlation
 * id only, never the reason.
 */
public final class AdminActionExecutor {

  private static final System.Logger LOG = System.getLogger(AdminActionExecutor.class.getName());

  private final AdminAuditEntryRepository audit;
  private final AdminFollowUpRepository followUps;
  private final EventPublisher events;
  private final Clock clock;
  private final IdGenerator ids;
  private final Duration retryInterval;

  public AdminActionExecutor(
      AdminAuditEntryRepository audit,
      AdminFollowUpRepository followUps,
      EventPublisher events,
      Clock clock,
      IdGenerator ids,
      Duration retryInterval) {
    this.audit = audit;
    this.followUps = followUps;
    this.events = events;
    this.clock = clock;
    this.ids = ids;
    this.retryInterval = retryInterval;
  }

  /** Calls the owner, then audits the outcome. */
  public <T> AdminActionResult<T> run(UUID correlationId, AdminId admin, Step<T> step) {
    pending(correlationId, step.action(), step.targetId());
    return record(correlationId, admin, step, step.owner().get());
  }

  /** The INFO line that lets an operator find a step whose audit write failed (A46). */
  public void pending(UUID correlationId, AdminAction action, String targetId) {
    LOG.log(
        Level.INFO,
        "AUDIT_PENDING action="
            + action
            + " target="
            + targetId
            + " correlationId="
            + correlationId);
  }

  /** Audits an owner result that was obtained by the caller. */
  public <T> AdminActionResult<T> record(
      UUID correlationId, AdminId admin, Step<T> step, Result<T> owner) {
    boolean accepted = owner.isSuccess();
    String code = accepted ? null : owner.error().code();
    ErrorKind kind = accepted ? null : owner.error().kind();
    Instant now = clock.instant();
    AdminAuditEntry entry =
        AdminAuditEntry.record(
            new AdminAuditEntryId(ids.newUuid()),
            admin,
            step.action(),
            step.targetType(),
            step.targetId(),
            step.reason(),
            step.before(),
            step.after(),
            accepted ? ActionOutcome.ACCEPTED : ActionOutcome.REJECTED,
            code,
            AuditSource.ADMIN_COMMAND,
            correlationId,
            now);
    try {
      persist(entry);
      if (!accepted && kind == ErrorKind.UNAVAILABLE && step.followUpTarget() != null) {
        followUps.insertIfAbsent(
            new AdminFollowUp(
                ids.newUuid(),
                correlationId,
                step.action(),
                step.followUpTarget(),
                step.followUpReasonCode(),
                admin,
                FollowUpStatus.PENDING,
                0,
                now.plus(retryInterval),
                null,
                now));
      }
    } catch (RuntimeException e) {
      throw failed(entry, correlationId, e);
    }
    return new AdminActionResult<>(
        step.action(),
        step.targetId(),
        entry.id(),
        entry.outcome(),
        code,
        kind,
        accepted ? owner.value() : null);
  }

  /** Writes an entry that came from an owner event (source OWNER_EVENT); no owner call. */
  public boolean recordOwnerEvent(AdminAuditEntry entry) {
    try {
      if (!audit.insertOwnerEventIfAbsent(entry)) {
        return false;
      }
      events.publish(recorded(entry));
      return true;
    } catch (RuntimeException e) {
      throw failed(entry, entry.correlationId(), e);
    }
  }

  /** Writes an entry and publishes #38 (used by the report download and the setting update). */
  public void persist(AdminAuditEntry entry) {
    audit.save(entry);
    events.publish(recorded(entry));
  }

  /** The #38 of an entry; the free reason stays in the audit row (P3-BC14-PII). */
  public static ModerationActionRecorded recorded(AdminAuditEntry entry) {
    return new ModerationActionRecorded(
        entry.id().value(),
        entry.adminId(),
        entry.action().name(),
        entry.targetType().name(),
        entry.targetId(),
        null,
        entry.outcome().name(),
        entry.at());
  }

  /** Logs the single ERROR line of a failed audit write and returns the exception to throw. */
  public AuditWriteFailedException failed(
      AdminAuditEntry entry, UUID correlationId, RuntimeException cause) {
    return failedWrite(entry.action(), entry.targetId(), correlationId, cause);
  }

  /** As {@link #failed} for a write that has no entry at hand (the moderation case row). */
  public AuditWriteFailedException failedWrite(
      AdminAction action, String targetId, UUID correlationId, RuntimeException cause) {
    LOG.log(
        Level.ERROR,
        "AUDIT_FAILED action="
            + action
            + " target="
            + targetId
            + " correlationId="
            + correlationId
            + " error="
            + cause.getClass().getSimpleName());
    return new AuditWriteFailedException(correlationId, cause);
  }

  /** An optimistic-lock conflict (Spring's exception, matched by name: no Spring here). */
  public static boolean isConflict(Throwable t) {
    for (Class<?> c = t.getClass(); c != null; c = c.getSuperclass()) {
      if (c.getSimpleName().equals("OptimisticLockingFailureException")) {
        return true;
      }
    }
    return false;
  }
}
