package org.jobsite.applicationtracking.application;

import java.util.List;
import java.util.Objects;
import org.jobsite.applicationtracking.application.command.ApplyToJobHandler;
import org.jobsite.applicationtracking.application.command.ChangeApplicationStatusHandler;
import org.jobsite.applicationtracking.application.command.CloseApplicationHandler;
import org.jobsite.applicationtracking.application.command.CommandDependencies;
import org.jobsite.applicationtracking.application.command.HideApplicantApplicationsHandler;
import org.jobsite.applicationtracking.application.command.OpenApplicationHandler;
import org.jobsite.applicationtracking.application.command.PurgeApplicantDataHandler;
import org.jobsite.applicationtracking.application.command.PurgedSeekerGuard;
import org.jobsite.applicationtracking.application.command.RegisterJobClosureHandler;
import org.jobsite.applicationtracking.application.command.ShowApplicantApplicationsHandler;
import org.jobsite.applicationtracking.application.command.WithdrawApplicationHandler;
import org.jobsite.applicationtracking.application.process.ApplicationClosureWorker;
import org.jobsite.applicationtracking.application.query.FindApplicationSummaryHandler;
import org.jobsite.applicationtracking.application.query.GetMyApplicationHandler;
import org.jobsite.applicationtracking.application.query.ListEmployerApplicationsHandler;
import org.jobsite.applicationtracking.application.query.ListMyApplicationsHandler;
import org.jobsite.applicationtracking.application.subscriber.OnAccountDeletionRequested;
import org.jobsite.applicationtracking.application.subscriber.OnJobExpired;
import org.jobsite.applicationtracking.application.subscriber.OnJobSeekerDeactivated;
import org.jobsite.applicationtracking.application.subscriber.OnJobSeekerReactivated;
import org.jobsite.applicationtracking.application.subscriber.OnJobSuspended;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.application.HandlerSet;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.application.ModuleId;
import org.jobsite.buildingblocks.application.QueryHandler;

/** Composition of the BC-13 application layer (Foundations section 5.6, seam TS-2). */
public final class ApplicationTrackingApplicationModule {

  public static final ModuleId ID = new ModuleId("application-tracking");

  private ApplicationTrackingApplicationModule() {}

  /** The handler set with the package defaults (CV link 5 minutes, closure batch 100). */
  public static HandlerSet handlers(ApplicationTrackingDependencies deps) {
    return handlers(deps, ApplicationTrackingSettings.DEFAULT);
  }

  public static HandlerSet handlers(
      ApplicationTrackingDependencies deps, ApplicationTrackingSettings settings) {
    Objects.requireNonNull(deps, "deps");
    Objects.requireNonNull(settings, "settings");
    CommandDependencies c = deps.forCommands();
    PurgedSeekerGuard guard = new PurgedSeekerGuard(deps.seekerLock(), deps.purgedSeekers());

    RegisterJobClosureHandler registerClosure = new RegisterJobClosureHandler(c);
    PurgeApplicantDataHandler purge = new PurgeApplicantDataHandler(c);
    HideApplicantApplicationsHandler hide = new HideApplicantApplicationsHandler(c, guard);
    ShowApplicantApplicationsHandler show = new ShowApplicantApplicationsHandler(c, guard);

    List<CommandHandler<?, ?>> commands =
        List.of(
            new ApplyToJobHandler(c, guard),
            new WithdrawApplicationHandler(c),
            new OpenApplicationHandler(c, settings.resumeLinkTtl()),
            new ChangeApplicationStatusHandler(c),
            registerClosure,
            new CloseApplicationHandler(c),
            purge,
            hide,
            show);
    List<QueryHandler<?, ?>> queries =
        List.of(
            new ListMyApplicationsHandler(deps.reads()),
            new GetMyApplicationHandler(deps.applications()),
            new ListEmployerApplicationsHandler(deps.reads(), deps.memberships()),
            new FindApplicationSummaryHandler(deps.applications()));
    List<IntegrationEventHandler<?>> events =
        List.of(
            new OnJobExpired(registerClosure),
            new OnJobSuspended(registerClosure),
            new OnAccountDeletionRequested(purge, deps.events(), deps.clock()),
            new OnJobSeekerDeactivated(hide),
            new OnJobSeekerReactivated(show));
    return new HandlerSet(ID, commands, queries, events);
  }

  /** The closure worker with the package defaults. */
  public static ApplicationClosureWorker closureWorker(
      ApplicationTrackingDependencies deps, CommandBus commands) {
    return closureWorker(deps, commands, ApplicationTrackingSettings.DEFAULT);
  }

  public static ApplicationClosureWorker closureWorker(
      ApplicationTrackingDependencies deps,
      CommandBus commands,
      ApplicationTrackingSettings settings) {
    return new ApplicationClosureWorker(
        commands, deps.closures(), deps.reads(), deps.ids(), settings.closureBatch());
  }
}
