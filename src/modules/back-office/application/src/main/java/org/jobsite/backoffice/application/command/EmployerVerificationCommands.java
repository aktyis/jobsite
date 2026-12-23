package org.jobsite.backoffice.application.command;

import java.util.List;
import org.jobsite.backoffice.domain.model.AdminAction;
import org.jobsite.backoffice.domain.model.AuditTargetType;
import org.jobsite.backoffice.domain.policy.AdminArea;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;

/** Slice S3: the verification officer's decisions (package 7). */
final class EmployerVerificationCommands {

  private EmployerVerificationCommands() {}

  static List<CommandHandler<?, ?>> handlers(AdminCommandSupport s) {
    var d = s.deps();
    return List.of(
        new AdminCommandHandler<>(
            ApproveEmployerVerification.class,
            s,
            ApproveEmployerVerification::actor,
            AdminArea.VERIFICATION,
            null,
            (c, run) ->
                run.step(
                    Step.of(
                        AdminAction.APPROVE_EMPLOYER_VERIFICATION,
                        AuditTargetType.EMPLOYER,
                        id(c.employerId()),
                        null,
                        () ->
                            d.verification().approve(c.employerId(), c.actor().userAccountId())))),
        new AdminCommandHandler<>(
            RejectEmployerVerification.class,
            s,
            RejectEmployerVerification::actor,
            AdminArea.VERIFICATION,
            RejectEmployerVerification::reason,
            (c, run) -> {
              var result =
                  run.step(
                      Step.of(
                          AdminAction.REJECT_EMPLOYER_VERIFICATION,
                          AuditTargetType.EMPLOYER,
                          id(c.employerId()),
                          run.reason(),
                          () ->
                              d.verification()
                                  .reject(
                                      c.employerId(), c.actor().userAccountId(), run.reason())));
              if (result != null && run.accepted()) {
                d.verificationQueue().delete(c.employerId());
              }
            }),
        new AdminCommandHandler<>(
            MarkEmployerContacted.class,
            s,
            MarkEmployerContacted::actor,
            AdminArea.VERIFICATION,
            null,
            (c, run) -> {
              run.step(
                  Step.of(
                      AdminAction.MARK_EMPLOYER_CONTACTED,
                      AuditTargetType.EMPLOYER,
                      id(c.employerId()),
                      null,
                      () ->
                          d.verification()
                              .markContacted(c.employerId(), c.actor().userAccountId(), c.note())));
              if (run.accepted()) {
                d.verificationQueue()
                    .find(c.employerId())
                    .ifPresent(e ->
                        d.verificationQueue().save(e.contacted(run.admin(), d.clock().instant())));
              }
            }),
        new AdminCommandHandler<>(
            ReturnToManualReview.class,
            s,
            ReturnToManualReview::actor,
            AdminArea.VERIFICATION,
            null,
            (c, run) -> {
              run.step(
                  Step.of(
                      AdminAction.RETURN_EMPLOYER_TO_MANUAL_REVIEW,
                      AuditTargetType.EMPLOYER,
                      id(c.employerId()),
                      null,
                      () ->
                          d.verification()
                              .returnToManualReview(c.employerId(), c.actor().userAccountId())));
              if (run.accepted()) {
                d.verificationQueue()
                    .find(c.employerId())
                    .ifPresent(e -> d.verificationQueue().save(e.backToPending()));
              }
            }),
        new AdminCommandHandler<>(
            RevokeEmployerVerification.class,
            s,
            RevokeEmployerVerification::actor,
            AdminArea.VERIFICATION,
            RevokeEmployerVerification::reason,
            (c, run) ->
                run.step(
                    Step.of(
                        AdminAction.REVOKE_EMPLOYER_VERIFICATION,
                        AuditTargetType.EMPLOYER,
                        id(c.employerId()),
                        run.reason(),
                        () ->
                            d.employers()
                                .revokeVerification(
                                    c.employerId(), c.actor().userAccountId(), run.reason())))));
  }

  static String id(EmployerId employerId) {
    return employerId.value().toString();
  }
}
