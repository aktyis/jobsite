package org.jobsite.activitytracking.application;

import java.util.ArrayList;
import java.util.List;
import org.jobsite.activitytracking.application.command.FailPurgeRunHandler;
import org.jobsite.activitytracking.application.command.FinishPurgeRunHandler;
import org.jobsite.activitytracking.application.command.PurgeActivityBatchHandler;
import org.jobsite.activitytracking.application.command.PurgeSeekerActivityService;
import org.jobsite.activitytracking.application.command.RecordConsentService;
import org.jobsite.activitytracking.application.command.StartPurgeRunHandler;
import org.jobsite.activitytracking.application.command.TrackActivityService;
import org.jobsite.activitytracking.application.process.RetentionPurgeProcess;
import org.jobsite.activitytracking.application.query.CountByTypeAndTargetHandler;
import org.jobsite.activitytracking.application.query.CountByTypeHandler;
import org.jobsite.activitytracking.application.query.GetPurgeRunsHandler;
import org.jobsite.activitytracking.application.query.GetRetentionPolicyHandler;
import org.jobsite.activitytracking.application.query.TopSearchesHandler;
import org.jobsite.activitytracking.application.subscriber.OnAccountDeletionRequested;
import org.jobsite.activitytracking.application.subscriber.OnAccountLocked;
import org.jobsite.activitytracking.application.subscriber.OnApplicationStatusChanged;
import org.jobsite.activitytracking.application.subscriber.OnBehaviorConsentChanged;
import org.jobsite.activitytracking.application.subscriber.OnCandidateAddedToTalentPool;
import org.jobsite.activitytracking.application.subscriber.OnCandidateHired;
import org.jobsite.activitytracking.application.subscriber.OnCandidateSearchPerformed;
import org.jobsite.activitytracking.application.subscriber.OnEmployerRegistered;
import org.jobsite.activitytracking.application.subscriber.OnJobApplied;
import org.jobsite.activitytracking.application.subscriber.OnJobPublished;
import org.jobsite.activitytracking.application.subscriber.OnJobSaved;
import org.jobsite.activitytracking.application.subscriber.OnJobSearched;
import org.jobsite.activitytracking.application.subscriber.OnJobSeekerReactivated;
import org.jobsite.activitytracking.application.subscriber.OnJobSeekerRegistered;
import org.jobsite.activitytracking.application.subscriber.OnJobViewed;
import org.jobsite.activitytracking.application.subscriber.OnMatchGenerated;
import org.jobsite.activitytracking.application.subscriber.OnOnboardingLevelCompleted;
import org.jobsite.activitytracking.application.subscriber.OnPartnerOnboarded;
import org.jobsite.activitytracking.application.subscriber.OnSearchSaved;
import org.jobsite.activitytracking.application.subscriber.OnShortlistGenerated;
import org.jobsite.activitytracking.application.subscriber.OnUserAccountActivated;
import org.jobsite.activitytracking.contracts.api.ActivityReportReader;
import org.jobsite.activitytracking.contracts.api.PurgeRunReader;
import org.jobsite.activitytracking.domain.policy.ConsentPolicy;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.application.HandlerSet;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.application.ModuleId;
import org.jobsite.buildingblocks.application.QueryBus;
import org.jobsite.buildingblocks.application.QueryHandler;

/** Composition of the BC-10 application layer (Foundations §5.6, seam TS-3). */
public final class ActivityTrackingApplicationModule {

  public static final ModuleId ID = new ModuleId("activity-tracking");

  private ActivityTrackingApplicationModule() {}

  public static HandlerSet handlers(ActivityTrackingDependencies d) {
    var settings = d.settings();
    var track =
        new TrackActivityService(
            d.records(),
            d.purgedSeekers(),
            new ConsentPolicy(d.consents()),
            settings.weights(),
            d.clock(),
            d.ids(),
            d.events());
    var consent = new RecordConsentService(d.consents(), d.purgedSeekers());
    var purge =
        new PurgeSeekerActivityService(
            d.records(), d.consents(), d.purgedSeekers(), d.queuedSignals());

    List<IntegrationEventHandler<?>> subscribers = new ArrayList<>();
    subscribers.add(new OnJobSeekerRegistered(track));
    subscribers.add(new OnOnboardingLevelCompleted(track));
    subscribers.add(new OnJobSeekerReactivated(track));
    subscribers.add(new OnEmployerRegistered(track));
    subscribers.add(new OnJobPublished(track));
    subscribers.add(new OnJobSearched(track));
    subscribers.add(new OnJobViewed(track));
    subscribers.add(new OnJobSaved(track));
    subscribers.add(new OnSearchSaved(track));
    subscribers.add(new OnMatchGenerated(track));
    subscribers.add(new OnShortlistGenerated(track));
    subscribers.add(new OnCandidateAddedToTalentPool(track));
    subscribers.add(new OnCandidateSearchPerformed(track));
    subscribers.add(new OnPartnerOnboarded(track));
    subscribers.add(new OnJobApplied(track));
    subscribers.add(new OnApplicationStatusChanged(track));
    subscribers.add(new OnCandidateHired(track));
    subscribers.add(new OnAccountLocked(track));
    subscribers.add(new OnUserAccountActivated(track));
    subscribers.add(new OnBehaviorConsentChanged(consent));
    subscribers.add(new OnAccountDeletionRequested(purge, d.events(), d.clock()));

    List<CommandHandler<?, ?>> commands = new ArrayList<>();
    commands.add(new StartPurgeRunHandler(d.purgeRuns(), d.clock(), d.ids()));
    commands.add(new PurgeActivityBatchHandler(d.records()));
    commands.add(new FinishPurgeRunHandler(d.purgeRuns(), d.clock()));
    commands.add(new FailPurgeRunHandler(d.purgeRuns(), d.clock()));

    List<QueryHandler<?, ?>> queries = new ArrayList<>();
    queries.add(new GetPurgeRunsHandler(d.purgeRuns()));
    queries.add(new GetRetentionPolicyHandler(settings.retention()));
    queries.add(new CountByTypeHandler(d.reports()));
    queries.add(new CountByTypeAndTargetHandler(d.reports()));
    queries.add(new TopSearchesHandler(d.reports()));
    return new HandlerSet(ID, commands, queries, subscribers);
  }

  /** The published report reader, over the module's query bus. */
  public static ActivityReportReader reportReader(QueryBus bus) {
    return new ActivityReportReaderFacade(bus);
  }

  /** The published purge-run reader, over the module's query bus. */
  public static PurgeRunReader purgeRunReader(QueryBus bus) {
    return new PurgeRunReaderFacade(bus);
  }

  /** The retention purge; its steps run as system commands on {@code commands}. */
  public static RetentionPurgeProcess retentionPurgeProcess(
      ActivityTrackingDependencies d, CommandBus commands) {
    return new RetentionPurgeProcess(
        commands, d.settings().retention(), d.settings().purgeBatchSize(), d.ids());
  }
}
