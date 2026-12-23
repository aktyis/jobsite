package org.jobsite.backoffice.application.command;

import java.util.Optional;
import org.jobsite.backoffice.domain.model.AdminAction;
import org.jobsite.backoffice.domain.model.AdminActionResult;
import org.jobsite.backoffice.domain.model.AuditTargetType;
import org.jobsite.backoffice.domain.model.BackOfficeErrors;
import org.jobsite.backoffice.domain.model.ModerationCase;
import org.jobsite.backoffice.domain.model.ModerationCaseId;
import org.jobsite.backoffice.domain.model.ModerationCaseResult;
import org.jobsite.backoffice.domain.model.PostingSummary;
import org.jobsite.backoffice.domain.policy.AdminAccessPolicy;
import org.jobsite.backoffice.domain.policy.AdminArea;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;

/**
 * Slice S6: suspends, removes or reinstates a posting. REMOVE is suspend then remove (INV-BC14-12,
 * G-XQ-42); one {@code ModerationCase} records the decision (INV-BC14-03).
 */
public final class ModerateJobPostingHandler
    implements CommandHandler<ModerateJobPosting, ModerationCaseResult> {

  private final AdminCommandSupport support;

  public ModerateJobPostingHandler(AdminCommandSupport support) {
    this.support = support;
  }

  @Override
  public Class<ModerateJobPosting> commandType() {
    return ModerateJobPosting.class;
  }

  @Override
  public Result<ModerationCaseResult> handle(ModerateJobPosting c) {
    CommandDependencies d = support.deps();
    Result<Void> access = AdminAccessPolicy.check(c.actor(), AdminArea.ADMIN_ONLY);
    if (access.isFailure()) {
      return Result.failure(access.error());
    }
    Result<ModerationCase> decided =
        ModerationCase.decide(
            new ModerationCaseId(d.ids().newUuid()),
            c.jobPostingId(),
            c.decision(),
            c.reasonCode(),
            c.reason(),
            AdminCommandSupport.adminOf(c.actor()),
            d.clock().instant());
    if (decided.isFailure()) {
      return Result.failure(decided.error());
    }
    ModerationCase moderationCase = decided.value();
    Run run =
        new Run(
            support.executor(),
            moderationCase.moderatorId(),
            moderationCase.reason(),
            d.ids().newUuid());
    try {
      Result<Void> failure = route(d, run, moderationCase, c.jobPostingId());
      if (failure != null) {
        return Result.failure(failure.error());
      }
    } catch (AuditWriteFailedException e) {
      return Result.failure(BackOfficeErrors.auditFailed());
    }
    var last = run.steps().get(run.steps().size() - 1);
    moderationCase.recordOutcome(last.outcome(), last.ownerErrorCode(), last.auditEntryId());
    try {
      d.moderationCases().save(moderationCase);
    } catch (RuntimeException e) {
      if (AdminActionExecutor.isConflict(e)) {
        return Result.failure(BackOfficeErrors.concurrentModification());
      }
      support.executor().failedWrite(last.action(), last.targetId(), run.correlationId(), e);
      return Result.failure(BackOfficeErrors.auditFailed());
    }
    return Result.success(new ModerationCaseResult(moderationCase.id(), run.result()));
  }

  /** Runs the owner steps; returns a Failure to give up before any owner call, else null. */
  private Result<Void> route(
      CommandDependencies d, Run run, ModerationCase moderationCase, JobPostingId id) {
    String target = id.value().toString();
    String reason = moderationCase.reason();
    switch (moderationCase.decision()) {
      case SUSPEND -> run.step(suspend(d, run, moderationCase, id, target));
      case REINSTATE ->
          run.step(
              Step.of(
                  AdminAction.REINSTATE_JOB_POSTING,
                  AuditTargetType.JOB_POSTING,
                  target,
                  reason,
                  () -> d.jobPostings().reinstate(id, run.admin())));
      case REMOVE -> {
        Result<Optional<PostingSummary>> found = d.jobPostings().findPosting(id);
        if (found.isFailure()) {
          return Result.failure(BackOfficeErrors.upstreamUnavailable());
        }
        if (found.value().isEmpty()) {
          return Result.failure(BackOfficeErrors.postingNotFound());
        }
        if (!"SUSPENDED".equals(found.value().get().status())) {
          AdminActionResult<Void> suspended = run.step(suspend(d, run, moderationCase, id, target));
          moderationCase.recordSuspendStep(suspended.auditEntryId());
        }
        if (!run.rejected()) {
          run.step(
              Step.of(
                  AdminAction.REMOVE_JOB_POSTING,
                  AuditTargetType.JOB_POSTING,
                  target,
                  reason,
                  () -> d.jobPostings().remove(id, run.admin(), reason)));
        }
      }
    }
    return null;
  }

  private static Step<Void> suspend(
      CommandDependencies d,
      Run run,
      ModerationCase moderationCase,
      JobPostingId id,
      String target) {
    return Step.of(
        AdminAction.SUSPEND_JOB_POSTING,
        AuditTargetType.JOB_POSTING,
        target,
        moderationCase.reason(),
        () ->
            d.jobPostings()
                .suspend(id, run.admin(), moderationCase.reasonCode(), moderationCase.reason()));
  }
}
