package org.jobsite.jobseekerprofile.application;

import java.util.List;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.application.HandlerSet;
import org.jobsite.buildingblocks.application.ModuleId;
import org.jobsite.buildingblocks.application.QueryBus;
import org.jobsite.jobseekerprofile.application.command.AddSupplementaryDocumentHandler;
import org.jobsite.jobseekerprofile.application.command.ApplyParseSuggestionsHandler;
import org.jobsite.jobseekerprofile.application.command.ChangeBehaviorConsentHandler;
import org.jobsite.jobseekerprofile.application.command.ChangeProfileVisibilityHandler;
import org.jobsite.jobseekerprofile.application.command.CompleteOnboardingLevelHandler;
import org.jobsite.jobseekerprofile.application.command.DeactivateJobSeekerHandler;
import org.jobsite.jobseekerprofile.application.command.DeleteSupplementaryDocumentHandler;
import org.jobsite.jobseekerprofile.application.command.DisablePublicProfileLinkHandler;
import org.jobsite.jobseekerprofile.application.command.DismissNudgesHandler;
import org.jobsite.jobseekerprofile.application.command.EditProfileSectionHandler;
import org.jobsite.jobseekerprofile.application.command.EnablePublicProfileLinkHandler;
import org.jobsite.jobseekerprofile.application.command.FlagRetiredSkillsHandler;
import org.jobsite.jobseekerprofile.application.command.IssueSupplementaryDocumentUrlHandler;
import org.jobsite.jobseekerprofile.application.command.MarkJobSeekerDeletedHandler;
import org.jobsite.jobseekerprofile.application.command.ReactivateJobSeekerHandler;
import org.jobsite.jobseekerprofile.application.command.RegisterJobSeekerHandler;
import org.jobsite.jobseekerprofile.application.command.RenameSupplementaryDocumentHandler;
import org.jobsite.jobseekerprofile.application.command.RequestAccountDeletionHandler;
import org.jobsite.jobseekerprofile.application.command.SectionMapper;
import org.jobsite.jobseekerprofile.application.command.Seekers;
import org.jobsite.jobseekerprofile.application.command.SetJobPreferencesHandler;
import org.jobsite.jobseekerprofile.application.command.UploadResumeHandler;
import org.jobsite.jobseekerprofile.application.process.AccountDeletionReconciler;
import org.jobsite.jobseekerprofile.application.process.OnAccountDeletionCompletedMarkDeleted;
import org.jobsite.jobseekerprofile.application.process.OnAccountDeletionRequested;
import org.jobsite.jobseekerprofile.application.process.OnSeekerDataPurged;
import org.jobsite.jobseekerprofile.application.process.ReconcileAccountDeletionHandler;
import org.jobsite.jobseekerprofile.application.process.RetiredSkillFlagRunner;
import org.jobsite.jobseekerprofile.application.query.ExportMyDataHandler;
import org.jobsite.jobseekerprofile.application.query.FindConfirmedProfileHandler;
import org.jobsite.jobseekerprofile.application.query.FindJobSeekerAccountHandler;
import org.jobsite.jobseekerprofile.application.query.FindParseDecisionsHandler;
import org.jobsite.jobseekerprofile.application.query.GetAccountDeletionStatusHandler;
import org.jobsite.jobseekerprofile.application.query.GetCandidateProfileHandler;
import org.jobsite.jobseekerprofile.application.query.GetMyProfileHandler;
import org.jobsite.jobseekerprofile.application.query.GetProfileCompletenessHandler;
import org.jobsite.jobseekerprofile.application.query.GetPublicProfileHandler;
import org.jobsite.jobseekerprofile.application.query.GetUploadRulesHandler;
import org.jobsite.jobseekerprofile.application.query.ListAccountDeletionsHandler;
import org.jobsite.jobseekerprofile.application.query.SearchJobSeekerAccountsHandler;
import org.jobsite.jobseekerprofile.application.subscriber.OnResumeParsed;
import org.jobsite.jobseekerprofile.application.subscriber.OnResumeParsingFailed;
import org.jobsite.jobseekerprofile.application.subscriber.OnTaxonomyUpdated;
import org.jobsite.jobseekerprofile.application.subscriber.OnUserAccountActivated;
import org.jobsite.jobseekerprofile.contracts.api.JobSeekerAdminCommands;
import org.jobsite.jobseekerprofile.contracts.api.JobSeekerAdminReader;
import org.jobsite.jobseekerprofile.contracts.api.SeekerProfileReader;

/** The single place BC-04 handlers are constructed (Foundations §5.6; seam TS-2). */
public final class JobSeekerProfileApplicationModule {

  public static final ModuleId MODULE = new ModuleId("job-seeker-profile");

  private JobSeekerProfileApplicationModule() {}

  public static HandlerSet handlers(JobSeekerProfileDependencies d) {
    Seekers seekers = new Seekers(d.seekers());
    SectionMapper mapper = new SectionMapper(d.taxonomy(), d.ids());
    MarkJobSeekerDeletedHandler markDeleted = new MarkJobSeekerDeletedHandler(seekers, d.clock());
    return new HandlerSet(
        MODULE,
        List.of(
            new RegisterJobSeekerHandler(d.seekers(), d.identity(), d.events(), d.clock()),
            new EditProfileSectionHandler(seekers, mapper, d.events()),
            new CompleteOnboardingLevelHandler(seekers, d.events()),
            new SetJobPreferencesHandler(seekers, d.taxonomy(), d.events()),
            new DismissNudgesHandler(seekers, d.clock()),
            new ChangeProfileVisibilityHandler(seekers, d.events()),
            new EnablePublicProfileLinkHandler(
                seekers, d.tokens(), d.publicProfileBaseUrl(), d.clock()),
            new DisablePublicProfileLinkHandler(seekers),
            new ChangeBehaviorConsentHandler(seekers, d.events(), d.clock()),
            new UploadResumeHandler(seekers, d.documents(), d.events(), d.clock(), d.ids()),
            new ApplyParseSuggestionsHandler(seekers, mapper, d.events(), d.clock(), d.ids()),
            new AddSupplementaryDocumentHandler(seekers, d.documents(), d.clock()),
            new RenameSupplementaryDocumentHandler(seekers),
            new DeleteSupplementaryDocumentHandler(seekers, d.documents()),
            new IssueSupplementaryDocumentUrlHandler(d.seekers(), d.documents()),
            new DeactivateJobSeekerHandler(seekers, d.events(), d.clock()),
            new ReactivateJobSeekerHandler(seekers, d.events(), d.clock()),
            new RequestAccountDeletionHandler(seekers, d.events(), d.clock()),
            markDeleted,
            new FlagRetiredSkillsHandler(seekers),
            new ReconcileAccountDeletionHandler(
                d.deletions(), d.deletionTimeouts(), d.metrics(), d.events(), d.clock())),
        List.of(
            new GetMyProfileHandler(d.seekers()),
            new GetProfileCompletenessHandler(d.seekers()),
            new GetPublicProfileHandler(d.seekers()),
            new GetCandidateProfileHandler(d.seekers()),
            new ExportMyDataHandler(d.seekers()),
            new GetUploadRulesHandler(d.documents()),
            new GetAccountDeletionStatusHandler(d.deletions()),
            new ListAccountDeletionsHandler(d.deletions(), d.deletionTimeouts()),
            new FindConfirmedProfileHandler(d.seekers()),
            new FindParseDecisionsHandler(d.seekers()),
            new FindJobSeekerAccountHandler(d.seekers()),
            new SearchJobSeekerAccountsHandler(d.seekers())),
        List.of(
            new OnUserAccountActivated(d.seekers()),
            new OnResumeParsed(d.seekers(), d.parsedResumes()),
            new OnResumeParsingFailed(d.seekers()),
            new OnTaxonomyUpdated(d.seekers(), d.retiredSkillTasks(), d.clock()),
            new OnAccountDeletionRequested(d.deletions(), d.deletionTimeouts()),
            new OnSeekerDataPurged(d.deletions(), d.events(), d.clock()),
            new OnAccountDeletionCompletedMarkDeleted(markDeleted)));
  }

  public static SeekerProfileReader seekerProfileReader(QueryBus queries) {
    return new SeekerProfileReaderService(queries);
  }

  public static JobSeekerAdminReader jobSeekerAdminReader(QueryBus queries) {
    return new JobSeekerAdminReaderService(queries);
  }

  public static JobSeekerAdminCommands jobSeekerAdminCommands(CommandBus commands) {
    return new JobSeekerAdminCommandsService(commands);
  }

  public static AccountDeletionReconciler accountDeletionReconciler(
      JobSeekerProfileDependencies d, CommandBus commands) {
    return new AccountDeletionReconciler(d.deletions(), d.seekers(), d.metrics(), commands);
  }

  public static RetiredSkillFlagRunner retiredSkillFlagRunner(
      JobSeekerProfileDependencies d, CommandBus commands) {
    return new RetiredSkillFlagRunner(d.retiredSkillTasks(), commands);
  }
}
