package org.jobsite.employer.domain.model;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.jobsite.buildingblocks.domain.AggregateRoot;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.employer.domain.event.EmployerEvent;

/**
 * Aggregate {@code VerificationRequest} (package §5.2): one verification attempt of an employer.
 * Open states are {@code AUTO_CHECK_PENDING}, {@code MANUAL_REVIEW}, {@code CONTACTED}; {@code
 * VERIFIED} and {@code REJECTED} are final (INV-10).
 */
public final class VerificationRequest extends AggregateRoot<VerificationRequestId> {

  private final EmployerId employerId;
  private final Instant openedAt;
  private final List<VerificationDecision> decisions;
  private VerificationState state;
  private RegistryCheckResult autoCheckResult;
  private Instant closedAt;

  private VerificationRequest(
      VerificationRequestId id,
      long version,
      EmployerId employerId,
      VerificationState state,
      RegistryCheckResult autoCheckResult,
      List<VerificationDecision> decisions,
      Instant openedAt,
      Instant closedAt) {
    super(id, version);
    this.employerId = Objects.requireNonNull(employerId, "employerId");
    this.state = Objects.requireNonNull(state, "state");
    this.autoCheckResult = autoCheckResult;
    this.decisions = new ArrayList<>(decisions);
    this.openedAt = Objects.requireNonNull(openedAt, "openedAt");
    this.closedAt = closedAt;
  }

  /** Opens a request in {@code AUTO_CHECK_PENDING}; no registry call here (SAGA-EV-1). */
  public static VerificationRequest open(
      VerificationRequestId id, EmployerId employerId, Instant now) {
    return new VerificationRequest(
        id, 0L, employerId, VerificationState.AUTO_CHECK_PENDING, null, List.of(), now, null);
  }

  /** Loads a stored request (repository only). */
  public static VerificationRequest rehydrate(
      VerificationRequestId id,
      long version,
      EmployerId employerId,
      VerificationState state,
      RegistryCheckResult autoCheckResult,
      List<VerificationDecision> decisions,
      Instant openedAt,
      Instant closedAt) {
    return new VerificationRequest(
        id, version, employerId, state, autoCheckResult, decisions, openedAt, closedAt);
  }

  /**
   * INV-08: {@code VERIFIED} only when all three checks match, else {@code MANUAL_REVIEW} and #21b.
   * Only from {@code AUTO_CHECK_PENDING}.
   */
  public Result<VerificationState> recordAutoCheckResult(RegistryCheckResult result, Instant now) {
    if (state != VerificationState.AUTO_CHECK_PENDING) {
      return Result.failure(EmployerErrors.verificationInvalidTransition());
    }
    autoCheckResult = Objects.requireNonNull(result, "result");
    if (result.allMatch()) {
      close(VerificationState.VERIFIED, now);
    } else {
      state = VerificationState.MANUAL_REVIEW;
      raise(new EmployerEvent.AutoCheckFailed(employerId, result.failureReason(), now));
    }
    return Result.success(state);
  }

  /** Officer approval from {@code MANUAL_REVIEW} or {@code CONTACTED}. */
  public Result<Void> approve(UserAccountId officer, Instant now) {
    return decide(officer, DecisionType.APPROVED, null, now, VerificationState.VERIFIED);
  }

  /** INV-09: a rejection needs a reason and records #49. */
  public Result<Void> reject(UserAccountId officer, String reason, Instant now) {
    if (reason == null || reason.isBlank()) {
      return Result.failure(EmployerErrors.verificationReasonRequired());
    }
    Result<Void> length = FieldLimits.check("reason", reason, FieldLimits.DECISION_REASON);
    if (length.isFailure()) {
      return length;
    }
    String why = reason.trim();
    Result<Void> r = decide(officer, DecisionType.REJECTED, why, now, VerificationState.REJECTED);
    r.onSuccess(v -> raise(new EmployerEvent.VerificationRejected(employerId, why, now)));
    return r;
  }

  /** {@code MANUAL_REVIEW} → {@code CONTACTED}; the note is the decision reason. */
  public Result<Void> markContacted(UserAccountId officer, String note, Instant now) {
    if (state != VerificationState.MANUAL_REVIEW) {
      return Result.failure(EmployerErrors.verificationInvalidTransition());
    }
    Result<Void> length = FieldLimits.check("note", note, FieldLimits.DECISION_REASON);
    if (length.isFailure()) {
      return length;
    }
    return decide(officer, DecisionType.CONTACTED, note, now, VerificationState.CONTACTED);
  }

  /** {@code CONTACTED} → {@code MANUAL_REVIEW}. */
  public Result<Void> returnToManualReview(UserAccountId officer, Instant now) {
    if (state != VerificationState.CONTACTED) {
      return Result.failure(EmployerErrors.verificationInvalidTransition());
    }
    return decide(
        officer, DecisionType.RETURNED_TO_REVIEW, null, now, VerificationState.MANUAL_REVIEW);
  }

  private Result<Void> decide(
      UserAccountId officer,
      DecisionType decision,
      String reason,
      Instant now,
      VerificationState target) {
    if (state != VerificationState.MANUAL_REVIEW && state != VerificationState.CONTACTED) {
      return Result.failure(EmployerErrors.verificationInvalidTransition());
    }
    decisions.add(new VerificationDecision(officer, decision, reason, now));
    if (target.isOpen()) {
      state = target;
    } else {
      close(target, now);
    }
    return Result.success();
  }

  private void close(VerificationState terminal, Instant now) {
    state = terminal;
    closedAt = now;
  }

  /** {@code MANUAL} when an officer approved the request, else {@code AUTO}. */
  public VerificationMethod method() {
    return decisions.stream().anyMatch(d -> d.decision() == DecisionType.APPROVED)
        ? VerificationMethod.MANUAL
        : VerificationMethod.AUTO;
  }

  public EmployerId employerId() {
    return employerId;
  }

  public VerificationState state() {
    return state;
  }

  public RegistryCheckResult autoCheckResult() {
    return autoCheckResult;
  }

  public List<VerificationDecision> decisions() {
    return List.copyOf(decisions);
  }

  public Instant openedAt() {
    return openedAt;
  }

  public Instant closedAt() {
    return closedAt;
  }
}
