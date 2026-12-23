package org.jobsite.backoffice.application.command;

import java.lang.System.Logger.Level;
import java.time.Instant;
import java.util.Optional;
import org.jobsite.backoffice.domain.model.AdminAction;
import org.jobsite.backoffice.domain.model.AdminFollowUp;
import org.jobsite.backoffice.domain.model.BackOfficeErrors;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;

/**
 * System path of {@link AdminFollowUpRetrier}: one attempt of a stored IAM follow-up (Q-SAGA-03).
 * The role and MFA check is skipped on purpose; the original command passed it and the stored admin
 * id is used. The row is claimed first ({@code FOR UPDATE SKIP LOCKED}), so two nodes never attempt
 * the same follow-up.
 */
public final class RetryAdminFollowUpHandler implements CommandHandler<RetryAdminFollowUp, Void> {

  private static final System.Logger LOG =
      System.getLogger(RetryAdminFollowUpHandler.class.getName());

  private final AdminCommandSupport support;

  public RetryAdminFollowUpHandler(AdminCommandSupport support) {
    this.support = support;
  }

  @Override
  public Class<RetryAdminFollowUp> commandType() {
    return RetryAdminFollowUp.class;
  }

  @Override
  public Result<Void> handle(RetryAdminFollowUp c) {
    CommandDependencies d = support.deps();
    Instant now = d.clock().instant();
    Optional<AdminFollowUp> claimed = d.followUps().claim(c.followUpId(), now);
    if (claimed.isEmpty()) {
      return Result.success();
    }
    AdminFollowUp f = claimed.get();
    Step<Void> step =
        Step.followUp(
            f.action(),
            f.targetUserAccountId(),
            f.reasonCode(),
            () ->
                f.action() == AdminAction.ENABLE_USER_ACCOUNT
                    ? d.identity().enableUserAccount(f.targetUserAccountId(), f.adminId())
                    : d.identity()
                        .disableUserAccount(f.targetUserAccountId(), f.adminId(), f.reasonCode()));
    support.executor().pending(f.correlationId(), f.action(), step.targetId());
    Result<Void> owner = step.owner().get();
    if (owner.isSuccess()) {
      try {
        support.executor().record(f.correlationId(), f.adminId(), step, owner);
      } catch (AuditWriteFailedException e) {
        return Result.failure(BackOfficeErrors.auditFailed());
      }
      d.followUps().save(f.done());
      return Result.success();
    }
    boolean giveUp = !now.isBefore(f.createdAt().plus(c.giveUpAfter()));
    d.followUps().save(f.failed(owner.error().code(), now.plus(c.retryInterval()), giveUp));
    if (giveUp) {
      LOG.log(
          Level.ERROR,
          "FOLLOW_UP_GAVE_UP correlationId="
              + f.correlationId()
              + " action="
              + f.action()
              + " target="
              + step.targetId());
    }
    return Result.success();
  }
}
