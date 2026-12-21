package org.jobsite.employer.application;

import java.util.ArrayList;
import java.util.List;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.application.HandlerSet;
import org.jobsite.buildingblocks.application.ModuleId;
import org.jobsite.buildingblocks.application.QueryBus;
import org.jobsite.employer.application.command.AddCompanyImageHandler;
import org.jobsite.employer.application.command.AddMemberHandler;
import org.jobsite.employer.application.command.AdminActionHandler;
import org.jobsite.employer.application.command.ApproveVerificationCommand;
import org.jobsite.employer.application.command.BanEmployerCommand;
import org.jobsite.employer.application.command.ClaimAutoCheckBatchHandler;
import org.jobsite.employer.application.command.CompleteRegistrationStep2Handler;
import org.jobsite.employer.application.command.DeactivateEmployerCommand;
import org.jobsite.employer.application.command.DeleteCompanyDocumentHandler;
import org.jobsite.employer.application.command.IssueCompanyDocumentUrlHandler;
import org.jobsite.employer.application.command.IssueVerificationDocumentUrlHandler;
import org.jobsite.employer.application.command.MarkContactedCommand;
import org.jobsite.employer.application.command.OfficerDecisionHandler;
import org.jobsite.employer.application.command.RecordAutoCheckResultHandler;
import org.jobsite.employer.application.command.RegisterEmployerHandler;
import org.jobsite.employer.application.command.ReinstateEmployerCommand;
import org.jobsite.employer.application.command.RejectVerificationCommand;
import org.jobsite.employer.application.command.RemoveCompanyImageHandler;
import org.jobsite.employer.application.command.RemoveMemberHandler;
import org.jobsite.employer.application.command.ReplaceCompanyDocumentHandler;
import org.jobsite.employer.application.command.RequestReverificationHandler;
import org.jobsite.employer.application.command.ReturnToManualReviewCommand;
import org.jobsite.employer.application.command.RevokeVerificationCommand;
import org.jobsite.employer.application.command.SetLogoHandler;
import org.jobsite.employer.application.command.SyncEmployerVerificationStatusHandler;
import org.jobsite.employer.application.command.UpdateCompanyProfileHandler;
import org.jobsite.employer.application.command.UploadCompanyDocumentHandler;
import org.jobsite.employer.application.process.EmployerVerificationProcess;
import org.jobsite.employer.application.process.VerificationAutoCheckWorker;
import org.jobsite.employer.application.process.VerificationStatusReconciler;
import org.jobsite.employer.application.query.EmployerQueries;
import org.jobsite.employer.application.subscriber.OnEmployerActivated;
import org.jobsite.employer.application.subscriber.OnEmployerRegistered;
import org.jobsite.employer.application.subscriber.OnUserAccountActivated;
import org.jobsite.employer.contracts.api.EmployerAdminCommands;
import org.jobsite.employer.contracts.api.EmployerAdminReader;
import org.jobsite.employer.contracts.api.EmployerMembershipReader;
import org.jobsite.employer.contracts.api.EmployerPublicProfileReader;
import org.jobsite.employer.contracts.api.EmployerVerificationReader;
import org.jobsite.employer.contracts.api.VerificationOfficerCommands;
import org.jobsite.employer.domain.service.AutomaticVerificationService;

/** Composition of the BC-05 application layer (Foundations §5.6, seam TS-1). */
public final class EmployerApplicationModule {

  public static final ModuleId ID = new ModuleId("employer");

  private EmployerApplicationModule() {}

  public static HandlerSet handlers(EmployerDependencies d) {
    var clock = d.clock();
    var events = d.events();
    var employers = d.employers();
    var requests = d.verificationRequests();
    var docs = d.documents();
    var s = d.settings();
    List<CommandHandler<?, ?>> commands = new ArrayList<>();
    commands.add(new RegisterEmployerHandler(employers, d.iam(), events, clock, d.ids()));
    commands.add(new CompleteRegistrationStep2Handler(employers, d.taxonomy(), events, clock));
    commands.add(new UpdateCompanyProfileHandler(employers, d.taxonomy(), events, clock));
    commands.add(new SetLogoHandler(employers, docs, events, clock));
    commands.add(new AddCompanyImageHandler(employers, docs, events, clock));
    commands.add(new RemoveCompanyImageHandler(employers, docs, events, clock));
    commands.add(new UploadCompanyDocumentHandler(employers, docs, events, clock));
    commands.add(new ReplaceCompanyDocumentHandler(employers, docs, events, clock));
    commands.add(new DeleteCompanyDocumentHandler(employers, docs, events, clock));
    commands.add(new IssueCompanyDocumentUrlHandler(employers, docs, s.signedUrlTtl()));
    commands.add(new AddMemberHandler(employers, d.iam(), clock));
    commands.add(new RemoveMemberHandler(employers, d.iam(), clock));
    commands.add(new RecordAutoCheckResultHandler(requests, events, clock));
    commands.add(new SyncEmployerVerificationStatusHandler(employers, requests, events, clock));
    commands.add(
        new ClaimAutoCheckBatchHandler(
            requests, employers, s.autoCheckBatch(), s.claimLease(), clock));
    commands.add(new RequestReverificationHandler(employers, requests, clock, d.ids()));
    commands.add(new IssueVerificationDocumentUrlHandler(employers, docs, s.signedUrlTtl()));
    commands.add(
        new OfficerDecisionHandler<>(
            ApproveVerificationCommand.class,
            ApproveVerificationCommand::employerId,
            true,
            (r, c, now) -> r.approve(c.officerId(), now),
            employers,
            requests,
            events,
            clock));
    commands.add(
        new OfficerDecisionHandler<>(
            RejectVerificationCommand.class,
            RejectVerificationCommand::employerId,
            false,
            (r, c, now) -> r.reject(c.officerId(), c.reason(), now),
            employers,
            requests,
            events,
            clock));
    commands.add(
        new OfficerDecisionHandler<>(
            MarkContactedCommand.class,
            MarkContactedCommand::employerId,
            false,
            (r, c, now) -> r.markContacted(c.officerId(), c.note(), now),
            employers,
            requests,
            events,
            clock));
    commands.add(
        new OfficerDecisionHandler<>(
            ReturnToManualReviewCommand.class,
            ReturnToManualReviewCommand::employerId,
            false,
            (r, c, now) -> r.returnToManualReview(c.officerId(), now),
            employers,
            requests,
            events,
            clock));
    commands.add(
        new AdminActionHandler<>(
            DeactivateEmployerCommand.class,
            DeactivateEmployerCommand::id,
            (e, c, now) -> e.deactivate(c.reason(), now),
            employers,
            events,
            clock));
    commands.add(
        new AdminActionHandler<>(
            BanEmployerCommand.class,
            BanEmployerCommand::id,
            (e, c, now) -> e.ban(c.reason(), now),
            employers,
            events,
            clock));
    commands.add(
        new AdminActionHandler<>(
            ReinstateEmployerCommand.class,
            ReinstateEmployerCommand::id,
            (e, c, now) -> e.reinstate(now),
            employers,
            events,
            clock));
    commands.add(
        new AdminActionHandler<>(
            RevokeVerificationCommand.class,
            RevokeVerificationCommand::id,
            (e, c, now) -> e.revokeVerification(c.reason(), now),
            employers,
            events,
            clock));
    return new HandlerSet(
        ID,
        commands,
        new EmployerQueries(employers, requests, docs).handlers(),
        List.of(
            new OnUserAccountActivated(employers, events, clock),
            new OnEmployerActivated(requests, clock, d.ids()),
            new OnEmployerRegistered()));
  }

  /** All six {@code contracts.api} interfaces in one object (one Spring bean). */
  public static EmployerFacade facade(CommandBus commands, QueryBus queries) {
    return new EmployerFacade(commands, queries);
  }

  public static EmployerMembershipReader membershipReader(QueryBus queries) {
    return new EmployerFacade(null, queries);
  }

  public static EmployerPublicProfileReader publicProfileReader(QueryBus queries) {
    return new EmployerFacade(null, queries);
  }

  public static VerificationOfficerCommands verificationOfficerCommands(CommandBus commands) {
    return new EmployerFacade(commands, null);
  }

  public static EmployerVerificationReader verificationReader(
      CommandBus commands, QueryBus queries) {
    return new EmployerFacade(commands, queries);
  }

  public static EmployerAdminCommands adminCommands(CommandBus commands) {
    return new EmployerFacade(commands, null);
  }

  public static EmployerAdminReader adminReader(QueryBus queries) {
    return new EmployerFacade(null, queries);
  }

  public static VerificationAutoCheckWorker autoCheckWorker(
      EmployerDependencies d, CommandBus commands, QueryBus queries) {
    return new VerificationAutoCheckWorker(
        commands,
        new AutomaticVerificationService(
            d.registry(), d.registryExecutor(), d.settings().registryTimeout(), d.clock()),
        d.ids());
  }

  public static VerificationStatusReconciler reconciler(
      EmployerDependencies d, CommandBus commands, QueryBus queries) {
    return new VerificationStatusReconciler(commands, queries, d.ids());
  }

  public static EmployerVerificationProcess verificationProcess(CommandBus commands) {
    return new EmployerVerificationProcess(commands);
  }
}
