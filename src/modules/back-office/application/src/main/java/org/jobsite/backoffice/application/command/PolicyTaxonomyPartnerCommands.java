package org.jobsite.backoffice.application.command;

import java.util.List;
import java.util.TreeMap;
import org.jobsite.backoffice.domain.model.AdminAction;
import org.jobsite.backoffice.domain.model.AuditTargetType;
import org.jobsite.backoffice.domain.model.MatchingPolicySummary;
import org.jobsite.backoffice.domain.policy.AdminArea;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.PartnerId;
import org.jobsite.buildingblocks.sharedkernel.TaxonomyVersion;

/** Slice S7: matching policy, taxonomy release and partner administration. */
final class PolicyTaxonomyPartnerCommands {

  private PolicyTaxonomyPartnerCommands() {}

  static List<CommandHandler<?, ?>> handlers(AdminCommandSupport s) {
    CommandDependencies d = s.deps();
    return List.of(
        new AdminCommandHandler<>(
            AdjustMatchingPolicy.class,
            s,
            AdjustMatchingPolicy::actor,
            AdminArea.MATCHING_POLICY,
            AdjustMatchingPolicy::reason,
            (c, run) -> {
              d.locks().lockMatchingPolicy();
              String before = describeActive(d);
              run.pending(AdminAction.ADJUST_MATCHING_POLICY, "new");
              Result<Integer> owner =
                  d.matchingPolicy().adjust(c.weights(), c.threshold(), run.reason(), run.admin());
              String after =
                  owner.isSuccess()
                      ? "version=%d threshold=%d weights=%s"
                          .formatted(owner.value(), c.threshold(), new TreeMap<>(c.weights()))
                      : null;
              run.record(
                  new Step<>(
                      AdminAction.ADJUST_MATCHING_POLICY,
                      AuditTargetType.MATCHING_POLICY,
                      owner.isSuccess() ? String.valueOf(owner.value()) : "new",
                      run.reason(),
                      before,
                      after,
                      () -> owner,
                      null,
                      null),
                  owner);
            }),
        new AdminCommandHandler<>(
            RollbackMatchingPolicy.class,
            s,
            RollbackMatchingPolicy::actor,
            AdminArea.MATCHING_POLICY,
            RollbackMatchingPolicy::reason,
            (c, run) -> {
              d.locks().lockMatchingPolicy();
              String before = describeActive(d);
              String target = String.valueOf(c.toVersion());
              run.pending(AdminAction.ROLLBACK_MATCHING_POLICY, target);
              Result<Integer> owner =
                  d.matchingPolicy().rollBack(c.toVersion(), run.reason(), run.admin());
              run.record(
                  new Step<>(
                      AdminAction.ROLLBACK_MATCHING_POLICY,
                      AuditTargetType.MATCHING_POLICY,
                      owner.isSuccess() ? String.valueOf(owner.value()) : target,
                      run.reason(),
                      before,
                      owner.isSuccess()
                          ? "version=%d restored from version %d"
                              .formatted(owner.value(), c.toVersion())
                          : null,
                      () -> owner,
                      null,
                      null),
                  owner);
            }),
        new AdminCommandHandler<>(
            PublishTaxonomyRelease.class,
            s,
            PublishTaxonomyRelease::actor,
            AdminArea.ADMIN_ONLY,
            null,
            (c, run) -> {
              run.pending(AdminAction.PUBLISH_TAXONOMY_RELEASE, "release");
              Result<TaxonomyVersion> owner = d.taxonomy().publishRelease(run.admin());
              run.record(
                  Step.of(
                      AdminAction.PUBLISH_TAXONOMY_RELEASE,
                      AuditTargetType.TAXONOMY,
                      owner.isSuccess() ? String.valueOf(owner.value().value()) : "release",
                      null,
                      () -> owner),
                  owner);
            }),
        partner(
            s,
            ApprovePartner.class,
            ApprovePartner::actor,
            ApprovePartner::partnerId,
            null,
            AdminAction.APPROVE_PARTNER,
            (id, run, reason) -> d.partnersAdmin().approve(id, run.admin())),
        partner(
            s,
            ReinstatePartner.class,
            ReinstatePartner::actor,
            ReinstatePartner::partnerId,
            null,
            AdminAction.REINSTATE_PARTNER,
            (id, run, reason) -> d.partnersAdmin().reinstate(id, run.admin())),
        partner(
            s,
            SuspendPartner.class,
            SuspendPartner::actor,
            SuspendPartner::partnerId,
            SuspendPartner::reason,
            AdminAction.SUSPEND_PARTNER,
            (id, run, reason) -> d.partnersAdmin().suspend(id, run.admin(), reason)),
        new AdminCommandHandler<>(
            SetPartnerRecommended.class,
            s,
            SetPartnerRecommended::actor,
            AdminArea.ADMIN_ONLY,
            null,
            (c, run) ->
                run.step(
                    Step.of(
                        AdminAction.SET_PARTNER_RECOMMENDED,
                        AuditTargetType.PARTNER,
                        c.partnerId().value().toString(),
                        null,
                        () ->
                            d.partnersAdmin()
                                .setMoLRecommended(c.partnerId(), run.admin(), c.recommended())))));
  }

  @FunctionalInterface
  private interface PartnerCall {
    Result<Void> call(PartnerId id, Run run, String reason);
  }

  private static <
          C extends
              org.jobsite.buildingblocks.application.Command<
                      org.jobsite.backoffice.domain.model.CompositeAdminActionResult>>
      CommandHandler<?, ?> partner(
          AdminCommandSupport s,
          Class<C> type,
          java.util.function.Function<C, org.jobsite.buildingblocks.sharedkernel.Actor> actor,
          java.util.function.Function<C, PartnerId> partner,
          java.util.function.Function<C, String> reason,
          AdminAction action,
          PartnerCall call) {
    return new AdminCommandHandler<>(
        type,
        s,
        actor,
        AdminArea.ADMIN_ONLY,
        reason,
        (c, run) ->
            run.step(
                Step.of(
                    action,
                    AuditTargetType.PARTNER,
                    partner.apply(c).value().toString(),
                    run.reason(),
                    () -> call.call(partner.apply(c), run, run.reason()))));
  }

  /** Best-effort one-line summary of the active policy; never blank, never fails the command. */
  private static String describeActive(CommandDependencies d) {
    Result<MatchingPolicySummary> active = d.matchingPolicy().activePolicy();
    if (active.isFailure()) {
      return "unknown";
    }
    MatchingPolicySummary p = active.value();
    return "version=%d threshold=%d weights=%s"
        .formatted(p.version(), p.threshold(), new TreeMap<>(p.weights()));
  }
}
