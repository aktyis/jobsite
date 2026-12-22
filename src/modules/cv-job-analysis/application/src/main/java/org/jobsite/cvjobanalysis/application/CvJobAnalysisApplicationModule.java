package org.jobsite.cvjobanalysis.application;

import java.util.List;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.application.HandlerSet;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.application.ModuleId;
import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.cvjobanalysis.application.command.AnalyzeJobPostingHandler;
import org.jobsite.cvjobanalysis.application.command.CommandDependencies;
import org.jobsite.cvjobanalysis.application.command.ParseResumeHandler;
import org.jobsite.cvjobanalysis.application.command.ProcessReNormalizationTaskHandler;
import org.jobsite.cvjobanalysis.application.command.PurgeGuard;
import org.jobsite.cvjobanalysis.application.command.PurgeSeekerDataHandler;
import org.jobsite.cvjobanalysis.application.command.RebuildSeekerProfileHandler;
import org.jobsite.cvjobanalysis.application.command.RecordParseDecisionsHandler;
import org.jobsite.cvjobanalysis.application.command.ScheduleReNormalizationHandler;
import org.jobsite.cvjobanalysis.application.command.UpdateConfidenceThresholdHandler;
import org.jobsite.cvjobanalysis.application.process.ReNormalizationWorker;
import org.jobsite.cvjobanalysis.application.query.ExpandQueryHandler;
import org.jobsite.cvjobanalysis.application.query.GetExtractedFieldsHandler;
import org.jobsite.cvjobanalysis.application.query.GetJobRequirementProfileHandler;
import org.jobsite.cvjobanalysis.application.query.GetSeekerMatchingProfileHandler;
import org.jobsite.cvjobanalysis.application.query.QueryDependencies;
import org.jobsite.cvjobanalysis.application.subscriber.OnAccountDeletionRequested;
import org.jobsite.cvjobanalysis.application.subscriber.OnJobPublished;
import org.jobsite.cvjobanalysis.application.subscriber.OnJobSeekerReactivated;
import org.jobsite.cvjobanalysis.application.subscriber.OnJobUpdated;
import org.jobsite.cvjobanalysis.application.subscriber.OnParsedInformationCorrectedRebuild;
import org.jobsite.cvjobanalysis.application.subscriber.OnParsedInformationCorrectedRecordFeedback;
import org.jobsite.cvjobanalysis.application.subscriber.OnProfileUpdated;
import org.jobsite.cvjobanalysis.application.subscriber.OnResumeUploaded;
import org.jobsite.cvjobanalysis.application.subscriber.OnSystemSettingChanged;
import org.jobsite.cvjobanalysis.application.subscriber.OnTaxonomyUpdated;

/** Composition of the BC-09 application layer (Foundations 5.6, seam TS-1). */
public final class CvJobAnalysisApplicationModule {

  public static final ModuleId ID = new ModuleId("cv-job-analysis");

  private CvJobAnalysisApplicationModule() {}

  public static HandlerSet handlers(CvJobAnalysisDependencies deps) {
    CommandDependencies d = commandDependencies(deps);
    PurgeGuard guard = new PurgeGuard(d.seekerLock(), d.purged());
    ParseResumeHandler parse = new ParseResumeHandler(d, guard);
    RecordParseDecisionsHandler decisions = new RecordParseDecisionsHandler(d, guard);
    RebuildSeekerProfileHandler rebuild = new RebuildSeekerProfileHandler(d, guard);
    AnalyzeJobPostingHandler analyze = new AnalyzeJobPostingHandler(d);
    ScheduleReNormalizationHandler schedule = new ScheduleReNormalizationHandler(d);
    ProcessReNormalizationTaskHandler process =
        new ProcessReNormalizationTaskHandler(d, guard, rebuild, analyze);
    PurgeSeekerDataHandler purge = new PurgeSeekerDataHandler(d);
    UpdateConfidenceThresholdHandler threshold = new UpdateConfidenceThresholdHandler(d);

    List<CommandHandler<?, ?>> commands =
        List.of(parse, decisions, rebuild, analyze, schedule, process, purge, threshold);
    QueryDependencies q =
        new QueryDependencies(
            deps.parsedResumes(),
            deps.seekerAnalyses(),
            deps.jobAnalyses(),
            deps.taxonomy(),
            deps.translator(),
            deps.similarity());
    List<QueryHandler<?, ?>> queries =
        List.of(
            new GetExtractedFieldsHandler(q.parsedResumes()),
            new GetSeekerMatchingProfileHandler(q.seekerAnalyses()),
            new GetJobRequirementProfileHandler(q.jobAnalyses()),
            new ExpandQueryHandler(q));
    List<IntegrationEventHandler<?>> events =
        List.of(
            new OnResumeUploaded(parse),
            new OnProfileUpdated(rebuild),
            new OnParsedInformationCorrectedRecordFeedback(decisions),
            new OnParsedInformationCorrectedRebuild(rebuild),
            new OnAccountDeletionRequested(purge, deps.events(), deps.clock()),
            new OnJobSeekerReactivated(rebuild),
            new OnJobPublished(analyze),
            new OnJobUpdated(analyze),
            new OnTaxonomyUpdated(schedule),
            new OnSystemSettingChanged(threshold));
    return new HandlerSet(ID, commands, queries, events);
  }

  /** The worker that drains the re-normalization queue (sends one command per task). */
  public static ReNormalizationWorker reNormalizationWorker(
      CvJobAnalysisDependencies deps, CommandBus commands) {
    return new ReNormalizationWorker(
        commands,
        deps.reNormalizationTasks(),
        deps.moduleSettings().renormalizationBatch(),
        deps.clock(),
        deps.ids());
  }

  private static CommandDependencies commandDependencies(CvJobAnalysisDependencies d) {
    return new CommandDependencies(
        d.parsedResumes(),
        d.seekerAnalyses(),
        d.jobAnalyses(),
        d.reNormalizationTasks(),
        d.purgedSeekers(),
        d.seekerLock(),
        d.settings(),
        d.textExtractor(),
        d.languageModel(),
        d.taxonomy(),
        d.seekerProfiles(),
        d.jobPostings(),
        d.similarity(),
        d.clock(),
        d.ids(),
        d.events());
  }
}
