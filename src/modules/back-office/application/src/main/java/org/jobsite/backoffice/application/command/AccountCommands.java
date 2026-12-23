package org.jobsite.backoffice.application.command;

import java.lang.System.Logger.Level;
import java.util.List;
import java.util.function.Function;
import org.jobsite.backoffice.domain.model.AdminAction;
import org.jobsite.backoffice.domain.model.AuditTargetType;
import org.jobsite.backoffice.domain.policy.AdminArea;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;

/** Slices S1 and S4: account recovery and the (de)activation of seekers and employers. */
final class AccountCommands {

  static final String DEACTIVATED_BY_ADMIN = "DEACTIVATED_BY_ADMIN";
  static final String BANNED = "BANNED";

  private static final System.Logger LOG = System.getLogger(AccountCommands.class.getName());

  private AccountCommands() {}

  static List<CommandHandler<?, ?>> handlers(AdminCommandSupport s) {
    CommandDependencies d = s.deps();
    return List.of(
        new AdminCommandHandler<>(
            TriggerPasswordReset.class,
            s,
            TriggerPasswordReset::actor,
            AdminArea.ADMIN_ONLY,
            null,
            (c, run) ->
                run.step(
                    Step.of(
                        AdminAction.TRIGGER_PASSWORD_RESET,
                        AuditTargetType.USER_ACCOUNT,
                        c.userAccountId().value().toString(),
                        null,
                        () -> d.identity().triggerPasswordReset(c.userAccountId(), run.admin())))),
        new AdminCommandHandler<>(
            UnlockAccount.class,
            s,
            UnlockAccount::actor,
            AdminArea.ADMIN_ONLY,
            null,
            (c, run) ->
                run.step(
                    Step.of(
                        AdminAction.UNLOCK_ACCOUNT,
                        AuditTargetType.USER_ACCOUNT,
                        c.userAccountId().value().toString(),
                        null,
                        () -> d.identity().unlockAccount(c.userAccountId(), run.admin())))),
        new AdminCommandHandler<>(
            DeactivateJobSeeker.class,
            s,
            DeactivateJobSeeker::actor,
            AdminArea.ADMIN_ONLY,
            DeactivateJobSeeker::reason,
            (c, run) -> {
              JobSeekerId id = c.jobSeekerId();
              run.step(
                  Step.of(
                      AdminAction.DEACTIVATE_JOB_SEEKER,
                      AuditTargetType.JOB_SEEKER,
                      id.value().toString(),
                      run.reason(),
                      () -> d.jobSeekers().deactivate(id, run.reason(), run.admin())));
              if (run.accepted()) {
                disable(d, run, new UserAccountId(id.value()), DEACTIVATED_BY_ADMIN, false);
              }
            }),
        new AdminCommandHandler<>(
            ReactivateJobSeeker.class,
            s,
            ReactivateJobSeeker::actor,
            AdminArea.ADMIN_ONLY,
            null,
            (c, run) -> {
              JobSeekerId id = c.jobSeekerId();
              run.step(
                  Step.of(
                      AdminAction.REACTIVATE_JOB_SEEKER,
                      AuditTargetType.JOB_SEEKER,
                      id.value().toString(),
                      null,
                      () -> d.jobSeekers().reactivate(id, run.admin())));
              if (run.accepted()) {
                enable(d, run, new UserAccountId(id.value()), false);
              }
            }),
        employerWithMembers(
            s,
            DeactivateEmployer.class,
            DeactivateEmployer::actor,
            DeactivateEmployer::employerId,
            DeactivateEmployer::reason,
            AdminAction.DEACTIVATE_EMPLOYER,
            DEACTIVATED_BY_ADMIN,
            (e, run, reason) -> d.employers().deactivate(e, run.admin(), reason)),
        employerWithMembers(
            s,
            BanEmployer.class,
            BanEmployer::actor,
            BanEmployer::employerId,
            BanEmployer::reason,
            AdminAction.BAN_EMPLOYER,
            BANNED,
            (e, run, reason) -> d.employers().ban(e, run.admin(), reason)),
        employerWithMembers(
            s,
            ReinstateEmployer.class,
            ReinstateEmployer::actor,
            ReinstateEmployer::employerId,
            null,
            AdminAction.REINSTATE_EMPLOYER,
            null,
            (e, run, reason) -> d.employers().reinstate(e, run.admin())));
  }

  @FunctionalInterface
  private interface OwnerCall {
    Result<Void> call(EmployerId employer, Run run, String reason);
  }

  /**
   * An employer status change followed by one IAM step per member. A null {@code disableCode} means
   * the IAM step is an enable (reinstatement).
   */
  private static <
          C extends
              org.jobsite.buildingblocks.application.Command<
                      org.jobsite.backoffice.domain.model.CompositeAdminActionResult>>
      CommandHandler<?, ?> employerWithMembers(
          AdminCommandSupport s,
          Class<C> type,
          Function<C, org.jobsite.buildingblocks.sharedkernel.Actor> actor,
          Function<C, EmployerId> employer,
          Function<C, String> reason,
          AdminAction action,
          String disableCode,
          OwnerCall owner) {
    CommandDependencies d = s.deps();
    return new AdminCommandHandler<>(
        type,
        s,
        actor,
        AdminArea.ADMIN_ONLY,
        reason,
        (c, run) -> {
          EmployerId id = employer.apply(c);
          run.step(
              Step.of(
                  action,
                  AuditTargetType.EMPLOYER,
                  id.value().toString(),
                  run.reason(),
                  () -> owner.call(id, run, run.reason())));
          if (!run.accepted()) {
            return;
          }
          Result<List<UserAccountId>> members = d.employers().memberAccounts(id);
          if (members.isFailure()) {
            // Known, documented gap (P3-BC14-DEFER-MEMBERS S2, not fixed by B1): the status
            // change is done; the members cannot be listed now. No step exists to retry, so an
            // operator is told by the log only (no personal data).
            LOG.log(
                Level.WARNING,
                "MEMBER_LOOKUP_FAILED employer="
                    + id.value()
                    + " correlationId="
                    + run.correlationId()
                    + " code="
                    + members.error().code());
            return;
          }
          // Each member is independent (P3-PH5-B, B1): a rejected or unavailable member does not
          // skip the others; an UNAVAILABLE one is stored as a follow-up by the executor.
          for (UserAccountId member : members.value()) {
            if (disableCode == null) {
              enable(d, run, member, true);
            } else {
              disable(d, run, member, disableCode, true);
            }
          }
        });
  }

  /** {@code independent}: a member of an employer; false keeps the stop-after-rejection guard. */
  private static void disable(
      CommandDependencies d, Run run, UserAccountId user, String reasonCode, boolean independent) {
    Step<Void> step =
        Step.followUp(
            AdminAction.DISABLE_USER_ACCOUNT,
            user,
            reasonCode,
            () -> d.identity().disableUserAccount(user, run.admin(), reasonCode));
    if (independent) {
      run.stepIndependent(step);
    } else {
      run.step(step);
    }
  }

  private static void enable(
      CommandDependencies d, Run run, UserAccountId user, boolean independent) {
    Step<Void> step =
        Step.followUp(
            AdminAction.ENABLE_USER_ACCOUNT,
            user,
            null,
            () -> d.identity().enableUserAccount(user, run.admin()));
    if (independent) {
      run.stepIndependent(step);
    } else {
      run.step(step);
    }
  }
}
