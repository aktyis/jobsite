package org.jobsite.backoffice.application.command;

import java.time.Duration;
import org.jobsite.backoffice.domain.model.BackOfficeErrors;
import org.jobsite.backoffice.domain.model.CompositeAdminActionResult;
import org.jobsite.backoffice.domain.model.ReasonPolicy;
import org.jobsite.backoffice.domain.policy.AdminAccessPolicy;
import org.jobsite.backoffice.domain.policy.AdminArea;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.AdminId;

/** What every routed command handler shares: access, reason, correlation id, audit failure. */
public final class AdminCommandSupport {

  private final CommandDependencies deps;
  private final AdminActionExecutor executor;

  public AdminCommandSupport(CommandDependencies deps, Duration retryInterval) {
    this.deps = deps;
    this.executor =
        new AdminActionExecutor(
            deps.auditEntries(),
            deps.followUps(),
            deps.events(),
            deps.clock(),
            deps.ids(),
            retryInterval);
  }

  public CommandDependencies deps() {
    return deps;
  }

  public AdminActionExecutor executor() {
    return executor;
  }

  /** The acting admin id of an authorised actor. */
  public static AdminId adminOf(Actor actor) {
    return AdminId.forUserAccount(actor.userAccountId());
  }

  /** Access check first (MFA before role), then the reason rule when one is required. */
  public Result<Run> prepare(Actor actor, AdminArea area, boolean reasonRequired, String reason) {
    Result<Void> access = AdminAccessPolicy.check(actor, area);
    if (access.isFailure()) {
      return Result.failure(access.error());
    }
    String trimmed = null;
    if (reasonRequired) {
      Result<String> checked = ReasonPolicy.requireReason(reason);
      if (checked.isFailure()) {
        return Result.failure(checked.error());
      }
      trimmed = checked.value();
    }
    return Result.success(new Run(executor, adminOf(actor), trimmed, deps.ids().newUuid()));
  }

  /** Runs the body; an audit write failure becomes BACK_OFFICE_AUDIT_FAILED (tx rolls back). */
  public Result<CompositeAdminActionResult> execute(
      Run run, java.util.function.Consumer<Run> body) {
    try {
      body.accept(run);
    } catch (AuditWriteFailedException e) {
      return Result.failure(BackOfficeErrors.auditFailed());
    }
    return Result.success(run.result());
  }

  /** Validates paging before any port call (INV-BC14-10). */
  public static Result<Void> checkPaging(int page, int size) {
    if (page < 0 || size < 1 || size > 100) {
      return Result.failure(BackOfficeErrors.invalidPage());
    }
    return Result.success();
  }
}
