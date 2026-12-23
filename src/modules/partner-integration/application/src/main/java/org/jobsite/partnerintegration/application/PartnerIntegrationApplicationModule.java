package org.jobsite.partnerintegration.application;

import java.util.ArrayList;
import java.util.List;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.application.HandlerSet;
import org.jobsite.buildingblocks.application.ModuleId;
import org.jobsite.buildingblocks.application.QueryBus;
import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.partnerintegration.application.command.ActivateDataMappingHandler;
import org.jobsite.partnerintegration.application.command.ApprovePartnerCommand;
import org.jobsite.partnerintegration.application.command.ClaimImportRunHandler;
import org.jobsite.partnerintegration.application.command.CompleteImportRunHandler;
import org.jobsite.partnerintegration.application.command.FailImportRunHandler;
import org.jobsite.partnerintegration.application.command.ImportPartnerFileHandler;
import org.jobsite.partnerintegration.application.command.ImportPartnerJobHandler;
import org.jobsite.partnerintegration.application.command.PartnerAdminHandler;
import org.jobsite.partnerintegration.application.command.RecordImportRowErrorHandler;
import org.jobsite.partnerintegration.application.command.RegisterPartnerHandler;
import org.jobsite.partnerintegration.application.command.ReinstatePartnerCommand;
import org.jobsite.partnerintegration.application.command.SaveDataMappingHandler;
import org.jobsite.partnerintegration.application.command.SetMoLRecommendedCommand;
import org.jobsite.partnerintegration.application.command.SuspendPartnerCommand;
import org.jobsite.partnerintegration.application.process.ImportRunWorker;
import org.jobsite.partnerintegration.application.query.FindPartnerSummaryHandler;
import org.jobsite.partnerintegration.application.query.GetDataMappingsHandler;
import org.jobsite.partnerintegration.application.query.GetImportRunHandler;
import org.jobsite.partnerintegration.application.query.GetPartnerHandler;
import org.jobsite.partnerintegration.application.query.GetStandardJobSchemaHandler;
import org.jobsite.partnerintegration.application.query.ListPartnersHandler;
import org.jobsite.partnerintegration.contracts.api.PartnerAdministrationApi;
import org.jobsite.partnerintegration.contracts.api.PartnerDirectoryReader;
import org.jobsite.partnerintegration.domain.policy.ImportFileLimits;
import org.jobsite.partnerintegration.domain.service.PartnerJobImporter;
import org.jobsite.partnerintegration.domain.service.PartnerJobSiteFactory;
import org.jobsite.partnerintegration.domain.service.PartnerJobTranslator;
import org.jobsite.partnerintegration.domain.service.PayloadHasher;
import org.jobsite.partnerintegration.domain.service.SourceTagger;

/** Composition of the BC-08 application layer (Foundations §5.6, seam TS-1). */
public final class PartnerIntegrationApplicationModule {

  public static final ModuleId ID = new ModuleId("partner-integration");

  private PartnerIntegrationApplicationModule() {}

  public static HandlerSet handlers(PartnerIntegrationDependencies d) {
    var partners = d.partners();
    var runs = d.runs();
    var clock = d.clock();
    var events = d.events();
    var settings = d.settings();
    var limits = new ImportFileLimits(settings.maxBytes(), settings.maxRows());
    var importer =
        new PartnerJobImporter(new PartnerJobTranslator(), new SourceTagger(), d.compliance());

    List<CommandHandler<?, ?>> commands = new ArrayList<>();
    commands.add(new RegisterPartnerHandler(partners, new PartnerJobSiteFactory(), clock, d.ids()));
    commands.add(
        new PartnerAdminHandler<SetMoLRecommendedCommand>(
            SetMoLRecommendedCommand.class,
            SetMoLRecommendedCommand::id,
            (p, c, now) -> p.setMoLRecommended(c.recommended(), c.adminId()),
            partners,
            events,
            clock));
    commands.add(
        new PartnerAdminHandler<ApprovePartnerCommand>(
            ApprovePartnerCommand.class,
            ApprovePartnerCommand::id,
            (p, c, now) -> p.approve(c.adminId(), now),
            partners,
            events,
            clock));
    commands.add(
        new PartnerAdminHandler<SuspendPartnerCommand>(
            SuspendPartnerCommand.class,
            SuspendPartnerCommand::id,
            (p, c, now) -> p.suspend(c.adminId(), c.reason(), now),
            partners,
            events,
            clock));
    commands.add(
        new PartnerAdminHandler<ReinstatePartnerCommand>(
            ReinstatePartnerCommand.class,
            ReinstatePartnerCommand::id,
            (p, c, now) -> p.reinstate(c.adminId(), now),
            partners,
            events,
            clock));
    commands.add(new SaveDataMappingHandler(partners, clock));
    commands.add(new ActivateDataMappingHandler(partners, d.compliance(), clock));
    commands.add(new ImportPartnerFileHandler(partners, runs, d.feed(), limits, clock, d.ids()));
    commands.add(new ClaimImportRunHandler(runs, clock, settings.stuckAfter()));
    commands.add(
        new ImportPartnerJobHandler(
            partners, d.references(), importer, new PayloadHasher(), events, clock));
    commands.add(new RecordImportRowErrorHandler(runs));
    commands.add(new CompleteImportRunHandler(runs, clock));
    commands.add(new FailImportRunHandler(runs, clock));

    List<QueryHandler<?, ?>> queries = new ArrayList<>();
    queries.add(new GetPartnerHandler(partners));
    queries.add(new GetDataMappingsHandler(partners, d.compliance()));
    queries.add(new GetImportRunHandler(partners, runs));
    queries.add(new GetStandardJobSchemaHandler(d.compliance(), d.guide()));
    queries.add(new FindPartnerSummaryHandler(partners));
    queries.add(new ListPartnersHandler(partners));
    return new HandlerSet(ID, commands, queries, List.of());
  }

  /** The published admin commands for BC-14, over the module's own bus. */
  public static PartnerAdministrationApi administrationApi(CommandBus bus) {
    return new PartnerAdministrationApiFacade(bus);
  }

  /** The published directory reader for BC-14, over the module's own bus. */
  public static PartnerDirectoryReader directoryReader(QueryBus bus) {
    return new PartnerDirectoryReaderFacade(bus);
  }

  /** The import run worker; its steps run as system commands on {@code bus}. */
  public static ImportRunWorker importRunWorker(
      PartnerIntegrationDependencies d, CommandBus commands, QueryBus queries) {
    return new ImportRunWorker(commands, d.feed(), d.ids());
  }
}
