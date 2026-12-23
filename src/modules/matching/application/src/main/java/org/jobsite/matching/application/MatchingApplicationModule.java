package org.jobsite.matching.application;

import java.util.List;
import java.util.Objects;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.application.HandlerSet;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.application.ModuleId;
import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.matching.application.command.AddCandidateToTalentPoolHandler;
import org.jobsite.matching.application.command.AddToShortlistHandler;
import org.jobsite.matching.application.command.AdjustMatchingPolicyHandler;
import org.jobsite.matching.application.command.ApplyJobPreferencesHandler;
import org.jobsite.matching.application.command.ChangeBehaviorConsentHandler;
import org.jobsite.matching.application.command.ChangeSeekerVisibilityHandler;
import org.jobsite.matching.application.command.CleanUpSeekerMembershipsHandler;
import org.jobsite.matching.application.command.CommandDependencies;
import org.jobsite.matching.application.command.DeactivateEmployerJobsHandler;
import org.jobsite.matching.application.command.DeactivateSeekerHandler;
import org.jobsite.matching.application.command.DismissRecommendationHandler;
import org.jobsite.matching.application.command.EnqueueSeekerRecalculationsHandler;
import org.jobsite.matching.application.command.GenerateShortlistHandler;
import org.jobsite.matching.application.command.IssueWeeklyRecommendationsForSeekerHandler;
import org.jobsite.matching.application.command.MarkJobNotRecommendableHandler;
import org.jobsite.matching.application.command.MarkJobRecommendableHandler;
import org.jobsite.matching.application.command.MarkRecommendationViewedHandler;
import org.jobsite.matching.application.command.PurgeSeekerDataHandler;
import org.jobsite.matching.application.command.PurgedSeekerGuard;
import org.jobsite.matching.application.command.ReactivateEmployerJobsHandler;
import org.jobsite.matching.application.command.ReactivateSeekerHandler;
import org.jobsite.matching.application.command.RecalculateCandidatesForJobHandler;
import org.jobsite.matching.application.command.RecalculateMatchesForSeekerHandler;
import org.jobsite.matching.application.command.RecordApplicationHandler;
import org.jobsite.matching.application.command.RecordBehaviorSignalHandler;
import org.jobsite.matching.application.command.RecordHireHandler;
import org.jobsite.matching.application.command.RefreshJobProjectionHandler;
import org.jobsite.matching.application.command.RefreshSeekerProjectionHandler;
import org.jobsite.matching.application.command.RemoveCandidateFromTalentPoolHandler;
import org.jobsite.matching.application.command.RemoveFromShortlistHandler;
import org.jobsite.matching.application.command.RollBackMatchingPolicyHandler;
import org.jobsite.matching.application.command.ScheduleFullRecalculationHandler;
import org.jobsite.matching.application.command.SearchCandidatesHandler;
import org.jobsite.matching.application.command.SetJobQualificationRequirementHandler;
import org.jobsite.matching.application.command.SetShortlistActiveViewHandler;
import org.jobsite.matching.application.command.WithdrawMatchesForJobHandler;
import org.jobsite.matching.application.process.RecalculationWorker;
import org.jobsite.matching.application.process.WeeklyRecommendationRunner;
import org.jobsite.matching.application.query.GetCandidateFitHandler;
import org.jobsite.matching.application.query.GetJobMatchSummariesHandler;
import org.jobsite.matching.application.query.GetJobQualificationRequirementHandler;
import org.jobsite.matching.application.query.GetJobRecommendationsHandler;
import org.jobsite.matching.application.query.GetMatchPercentagesHandler;
import org.jobsite.matching.application.query.GetMatchingPolicyHandler;
import org.jobsite.matching.application.query.GetMatchingPolicyHistoryHandler;
import org.jobsite.matching.application.query.GetRankedCandidatesHandler;
import org.jobsite.matching.application.query.GetRecommendedJobsHandler;
import org.jobsite.matching.application.query.GetShortlistHandler;
import org.jobsite.matching.application.query.GetTalentPoolHandler;
import org.jobsite.matching.application.query.QueryDependencies;
import org.jobsite.matching.application.subscriber.OnAccountDeletionRequested;
import org.jobsite.matching.application.subscriber.OnBehaviorConsentChanged;
import org.jobsite.matching.application.subscriber.OnBehaviorSignalRecorded;
import org.jobsite.matching.application.subscriber.OnCandidateHired;
import org.jobsite.matching.application.subscriber.OnEmployerDeactivated;
import org.jobsite.matching.application.subscriber.OnEmployerReactivated;
import org.jobsite.matching.application.subscriber.OnJobApplied;
import org.jobsite.matching.application.subscriber.OnJobArchived;
import org.jobsite.matching.application.subscriber.OnJobExpired;
import org.jobsite.matching.application.subscriber.OnJobPaused;
import org.jobsite.matching.application.subscriber.OnJobPreferencesChanged;
import org.jobsite.matching.application.subscriber.OnJobPublished;
import org.jobsite.matching.application.subscriber.OnJobRequirementProfileUpdated;
import org.jobsite.matching.application.subscriber.OnJobSeekerDeactivated;
import org.jobsite.matching.application.subscriber.OnJobSeekerReactivated;
import org.jobsite.matching.application.subscriber.OnJobSuspended;
import org.jobsite.matching.application.subscriber.OnMatchingWeightsChanged;
import org.jobsite.matching.application.subscriber.OnProfileVisibilityChanged;
import org.jobsite.matching.application.subscriber.OnSeekerMatchingProfileUpdated;

/** Composition of the BC-11 application layer (Foundations 5.6, seam TS-3). */
public final class MatchingApplicationModule {

  public static final ModuleId ID = new ModuleId("matching");

  private MatchingApplicationModule() {}

  public static HandlerSet handlers(MatchingDependencies deps) {
    Objects.requireNonNull(deps, "deps");
    CommandDependencies d = commandDependencies(deps);
    PurgedSeekerGuard guard = new PurgedSeekerGuard(d.seekerLock(), d.purged());

    AdjustMatchingPolicyHandler adjust = new AdjustMatchingPolicyHandler(d);
    RollBackMatchingPolicyHandler rollBack = new RollBackMatchingPolicyHandler(d);
    RefreshSeekerProjectionHandler refreshSeeker = new RefreshSeekerProjectionHandler(d, guard);
    RefreshJobProjectionHandler refreshJob = new RefreshJobProjectionHandler(d);
    ApplyJobPreferencesHandler preferences = new ApplyJobPreferencesHandler(d, guard);
    ChangeSeekerVisibilityHandler visibility = new ChangeSeekerVisibilityHandler(d, guard);
    DeactivateSeekerHandler deactivate = new DeactivateSeekerHandler(d, guard);
    ReactivateSeekerHandler reactivate = new ReactivateSeekerHandler(d, guard);
    ChangeBehaviorConsentHandler consent = new ChangeBehaviorConsentHandler(d, guard);
    MarkJobRecommendableHandler recommendable = new MarkJobRecommendableHandler(d);
    MarkJobNotRecommendableHandler notRecommendable = new MarkJobNotRecommendableHandler(d);
    SetShortlistActiveViewHandler activeView = new SetShortlistActiveViewHandler(d);
    DeactivateEmployerJobsHandler employerOff = new DeactivateEmployerJobsHandler(d);
    ReactivateEmployerJobsHandler employerOn = new ReactivateEmployerJobsHandler(d);
    RecordBehaviorSignalHandler signal = new RecordBehaviorSignalHandler(d, guard);
    RecordApplicationHandler applied = new RecordApplicationHandler(d, guard);
    RecordHireHandler hired = new RecordHireHandler(d, guard);
    RecalculateMatchesForSeekerHandler seekerChunk =
        new RecalculateMatchesForSeekerHandler(d, guard);
    WithdrawMatchesForJobHandler withdraw = new WithdrawMatchesForJobHandler(d);
    RecalculateCandidatesForJobHandler jobChunk =
        new RecalculateCandidatesForJobHandler(d, withdraw);
    GenerateShortlistHandler shortlist = new GenerateShortlistHandler(d);
    IssueWeeklyRecommendationsForSeekerHandler weekly =
        new IssueWeeklyRecommendationsForSeekerHandler(d, guard);
    ScheduleFullRecalculationHandler scheduleAll = new ScheduleFullRecalculationHandler(d);
    EnqueueSeekerRecalculationsHandler enqueueSeekers = new EnqueueSeekerRecalculationsHandler(d);
    CleanUpSeekerMembershipsHandler cleanUp = new CleanUpSeekerMembershipsHandler(d, guard);
    PurgeSeekerDataHandler purge = new PurgeSeekerDataHandler(d);

    List<CommandHandler<?, ?>> commands =
        List.of(
            adjust,
            rollBack,
            refreshSeeker,
            refreshJob,
            preferences,
            visibility,
            deactivate,
            reactivate,
            consent,
            recommendable,
            notRecommendable,
            activeView,
            employerOff,
            employerOn,
            signal,
            applied,
            hired,
            seekerChunk,
            jobChunk,
            withdraw,
            shortlist,
            weekly,
            scheduleAll,
            enqueueSeekers,
            cleanUp,
            purge,
            new AddToShortlistHandler(d, guard),
            new RemoveFromShortlistHandler(d),
            new AddCandidateToTalentPoolHandler(d, guard),
            new RemoveCandidateFromTalentPoolHandler(d),
            new SetJobQualificationRequirementHandler(d),
            new SearchCandidatesHandler(d),
            new MarkRecommendationViewedHandler(d, guard),
            new DismissRecommendationHandler(d, guard));

    QueryDependencies q =
        new QueryDependencies(
            deps.policies(),
            deps.matches(),
            deps.shortlists(),
            deps.talentPools(),
            deps.qualificationRequirements(),
            deps.recommendations(),
            deps.seekerViews(),
            deps.jobViews(),
            deps.behaviorProfiles(),
            deps.memberships());
    List<QueryHandler<?, ?>> queries =
        List.of(
            new GetJobRecommendationsHandler(q),
            new GetRankedCandidatesHandler(q),
            new GetTalentPoolHandler(q),
            new GetCandidateFitHandler(q),
            new GetShortlistHandler(q),
            new GetJobQualificationRequirementHandler(q),
            new GetJobMatchSummariesHandler(q),
            new GetMatchPercentagesHandler(q),
            new GetRecommendedJobsHandler(q),
            new GetMatchingPolicyHandler(q),
            new GetMatchingPolicyHistoryHandler(q));

    List<IntegrationEventHandler<?>> events =
        List.of(
            new OnSeekerMatchingProfileUpdated(refreshSeeker),
            new OnJobRequirementProfileUpdated(refreshJob),
            new OnJobPreferencesChanged(preferences),
            new OnProfileVisibilityChanged(visibility),
            new OnAccountDeletionRequested(purge, deps.events(), deps.clock()),
            new OnJobSeekerDeactivated(deactivate),
            new OnJobSeekerReactivated(reactivate),
            new OnBehaviorConsentChanged(consent),
            new OnJobPublished(recommendable),
            new OnJobPaused(notRecommendable),
            new OnJobExpired(notRecommendable),
            new OnJobArchived(notRecommendable),
            new OnJobSuspended(notRecommendable),
            new OnEmployerDeactivated(employerOff),
            new OnEmployerReactivated(employerOn),
            new OnBehaviorSignalRecorded(signal),
            new OnJobApplied(applied),
            new OnCandidateHired(hired),
            new OnMatchingWeightsChanged(scheduleAll));
    return new HandlerSet(ID, commands, queries, events);
  }

  /** The worker that drains the recalculation queue (sends one command per chunk). */
  public static RecalculationWorker recalculationWorker(
      MatchingDependencies deps, CommandBus commands) {
    MatchingSettings s = deps.settings();
    return new RecalculationWorker(
        commands,
        deps.tasks(),
        deps.clock(),
        s.workerLease(),
        s.workerMaxAttempts(),
        s.recalculationChunkSize());
  }

  /** The runner of the weekly recommendation batch. */
  public static WeeklyRecommendationRunner weeklyRecommendationRunner(
      MatchingDependencies deps, CommandBus commands) {
    return new WeeklyRecommendationRunner(
        commands,
        deps.seekerViews(),
        deps.weeklyRuns(),
        deps.clock(),
        deps.settings().weeklyBatch(),
        deps.ids().newUuid().toString());
  }

  private static CommandDependencies commandDependencies(MatchingDependencies d) {
    return new CommandDependencies(
        d.policies(),
        d.matches(),
        d.shortlists(),
        d.talentPools(),
        d.qualificationRequirements(),
        d.recommendations(),
        d.seekerViews(),
        d.jobViews(),
        d.behaviorProfiles(),
        d.outcomes(),
        d.tasks(),
        d.purgedSeekers(),
        d.weeklyRuns(),
        d.profileSource(),
        d.memberships(),
        d.taxonomy(),
        d.seekerLock(),
        d.inboxPurger(),
        d.scoring(),
        d.settings().recalculationChunkSize(),
        d.settings().defaultVisible(),
        d.clock(),
        d.ids(),
        d.events());
  }
}
