package org.jobsite.backoffice.domain.model;

import java.time.Instant;
import java.util.Objects;
import org.jobsite.buildingblocks.domain.AggregateRoot;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.AdminId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;

/**
 * One moderation decision on a job posting (package 5.3). Created by the decision; the outcome and
 * the audit entry references are recorded once the owner steps ran.
 */
public final class ModerationCase extends AggregateRoot<ModerationCaseId> {

  private final JobPostingId jobPostingId;
  private final ModerationDecision decision;
  private final ModerationReasonCode reasonCode;
  private final String reason;
  private final AdminId moderatorId;
  private final Instant decidedAt;
  private ActionOutcome outcome;
  private String ownerErrorCode;
  private AdminAuditEntryId auditEntryId;
  private AdminAuditEntryId suspendAuditEntryId;

  private ModerationCase(
      ModerationCaseId id,
      JobPostingId jobPostingId,
      ModerationDecision decision,
      ModerationReasonCode reasonCode,
      String reason,
      AdminId moderatorId,
      Instant decidedAt,
      ActionOutcome outcome,
      String ownerErrorCode,
      AdminAuditEntryId auditEntryId,
      AdminAuditEntryId suspendAuditEntryId,
      long version) {
    super(id, version);
    this.jobPostingId = Objects.requireNonNull(jobPostingId, "jobPostingId");
    this.decision = Objects.requireNonNull(decision, "decision");
    this.reasonCode = reasonCode;
    this.reason = Objects.requireNonNull(reason, "reason");
    this.moderatorId = Objects.requireNonNull(moderatorId, "moderatorId");
    this.decidedAt = Objects.requireNonNull(decidedAt, "decidedAt");
    this.outcome = outcome;
    this.ownerErrorCode = ownerErrorCode;
    this.auditEntryId = auditEntryId;
    this.suspendAuditEntryId = suspendAuditEntryId;
  }

  /**
   * A new case. The reason is trimmed (1 to 1000 characters); SUSPEND and REMOVE need a reason
   * code, REINSTATE has none.
   */
  public static Result<ModerationCase> decide(
      ModerationCaseId id,
      JobPostingId posting,
      ModerationDecision decision,
      ModerationReasonCode code,
      String reason,
      AdminId moderator,
      Instant now) {
    Result<String> trimmed = ReasonPolicy.requireReason(reason);
    if (trimmed.isFailure()) {
      return Result.failure(trimmed.error());
    }
    if (decision != ModerationDecision.REINSTATE && code == null) {
      return Result.failure(BackOfficeErrors.reasonCodeRequired());
    }
    ModerationReasonCode kept = decision == ModerationDecision.REINSTATE ? null : code;
    return Result.success(
        new ModerationCase(
            id,
            posting,
            decision,
            kept,
            trimmed.value(),
            moderator,
            now,
            null,
            null,
            null,
            null,
            0L));
  }

  /** Rebuilds a stored case (repositories only). */
  public static ModerationCase rehydrate(
      ModerationCaseId id,
      JobPostingId posting,
      ModerationDecision decision,
      ModerationReasonCode code,
      String reason,
      AdminId moderator,
      Instant decidedAt,
      ActionOutcome outcome,
      String ownerErrorCode,
      AdminAuditEntryId auditEntryId,
      AdminAuditEntryId suspendAuditEntryId,
      long version) {
    return new ModerationCase(
        id,
        posting,
        decision,
        code,
        reason,
        moderator,
        decidedAt,
        outcome,
        ownerErrorCode,
        auditEntryId,
        suspendAuditEntryId,
        version);
  }

  /** REMOVE ran the suspend step first. */
  public void recordSuspendStep(AdminAuditEntryId suspendEntry) {
    if (decision != ModerationDecision.REMOVE) {
      throw new IllegalStateException("only a REMOVE case has a suspend step");
    }
    if (suspendAuditEntryId != null) {
      throw new IllegalStateException("the suspend step is already recorded");
    }
    this.suspendAuditEntryId = Objects.requireNonNull(suspendEntry, "suspendEntry");
  }

  /** The outcome of the last step and the audit entry of the decision itself. */
  public void recordOutcome(ActionOutcome result, String errorCode, AdminAuditEntryId entry) {
    if (outcome != null) {
      throw new IllegalStateException("the outcome is already recorded");
    }
    this.outcome = Objects.requireNonNull(result, "result");
    this.ownerErrorCode = result == ActionOutcome.REJECTED ? errorCode : null;
    this.auditEntryId = Objects.requireNonNull(entry, "entry");
  }

  public JobPostingId jobPostingId() {
    return jobPostingId;
  }

  public ModerationDecision decision() {
    return decision;
  }

  public ModerationReasonCode reasonCode() {
    return reasonCode;
  }

  public String reason() {
    return reason;
  }

  public AdminId moderatorId() {
    return moderatorId;
  }

  public Instant decidedAt() {
    return decidedAt;
  }

  public ActionOutcome outcome() {
    return outcome;
  }

  public String ownerErrorCode() {
    return ownerErrorCode;
  }

  public AdminAuditEntryId auditEntryId() {
    return auditEntryId;
  }

  public AdminAuditEntryId suspendAuditEntryId() {
    return suspendAuditEntryId;
  }
}
