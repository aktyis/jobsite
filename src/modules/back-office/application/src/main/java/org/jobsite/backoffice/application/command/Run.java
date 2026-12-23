package org.jobsite.backoffice.application.command;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.jobsite.backoffice.domain.model.ActionOutcome;
import org.jobsite.backoffice.domain.model.AdminAction;
import org.jobsite.backoffice.domain.model.AdminActionResult;
import org.jobsite.backoffice.domain.model.CompositeAdminActionResult;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.AdminId;

/**
 * One routed command in progress (AdminActionChain, INV-BC14-12): steps run in order through the
 * executor with one correlation id. {@link #step} runs a step only if the last step was not
 * rejected (dependent chains: seeker, job moderation, the owner step of an employer command);
 * {@link #stepIndependent} always runs (the member steps of an employer command, Phase 5 B1).
 * {@link #rejected} and {@link #accepted} look at the last step added, whichever method added it.
 */
public final class Run {

  private final AdminActionExecutor executor;
  private final AdminId admin;
  private final String reason;
  private final UUID correlationId;
  private final List<AdminActionResult<?>> steps = new ArrayList<>();

  Run(AdminActionExecutor executor, AdminId admin, String reason, UUID correlationId) {
    this.executor = executor;
    this.admin = admin;
    this.reason = reason;
    this.correlationId = correlationId;
  }

  public AdminId admin() {
    return admin;
  }

  /** The trimmed reason, or null when the command has none. */
  public String reason() {
    return reason;
  }

  public UUID correlationId() {
    return correlationId;
  }

  /** Runs the step unless an earlier one was rejected; returns null when it was skipped. */
  public <T> AdminActionResult<T> step(Step<T> step) {
    if (rejected()) {
      return null;
    }
    AdminActionResult<T> result = executor.run(correlationId, admin, step);
    steps.add(result);
    return result;
  }

  /**
   * Runs the step whatever happened before: the per-member IAM steps of an employer command are
   * independent of each other (Phase 5 B1), so one rejected member must not skip the rest.
   */
  public <T> AdminActionResult<T> stepIndependent(Step<T> step) {
    AdminActionResult<T> result = executor.run(correlationId, admin, step);
    steps.add(result);
    return result;
  }

  /** Audits an owner result the handler obtained itself (the target is known only afterwards). */
  public <T> AdminActionResult<T> record(Step<T> step, Result<T> owner) {
    AdminActionResult<T> result = executor.record(correlationId, admin, step, owner);
    steps.add(result);
    return result;
  }

  /** Logs AUDIT_PENDING for a step whose owner call the handler makes itself. */
  public void pending(AdminAction action, String targetId) {
    executor.pending(correlationId, action, targetId);
  }

  /**
   * The last step added (by {@code step}, {@code stepIndependent} or {@code record}) was rejected.
   */
  public boolean rejected() {
    return !steps.isEmpty() && steps.get(steps.size() - 1).outcome() == ActionOutcome.REJECTED;
  }

  /** The last step added was accepted. */
  public boolean accepted() {
    return !steps.isEmpty() && steps.get(steps.size() - 1).outcome() == ActionOutcome.ACCEPTED;
  }

  public boolean firstStepAccepted() {
    return !steps.isEmpty() && steps.get(0).outcome() == ActionOutcome.ACCEPTED;
  }

  public List<AdminActionResult<?>> steps() {
    return List.copyOf(steps);
  }

  public CompositeAdminActionResult result() {
    return new CompositeAdminActionResult(correlationId, steps);
  }
}
