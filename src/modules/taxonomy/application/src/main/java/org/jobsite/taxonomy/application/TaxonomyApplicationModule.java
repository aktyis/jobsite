package org.jobsite.taxonomy.application;

import java.util.List;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.application.HandlerSet;
import org.jobsite.buildingblocks.application.ModuleId;
import org.jobsite.buildingblocks.application.QueryBus;
import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.taxonomy.application.command.TaxonomyAdministrationService;
import org.jobsite.taxonomy.application.command.TaxonomyCommandHandlers;
import org.jobsite.taxonomy.application.query.CheckTaxonomyCsvHandler;
import org.jobsite.taxonomy.application.query.ExportTaxonomyCsvHandler;
import org.jobsite.taxonomy.application.query.GetCurrentChangeSetHandler;
import org.jobsite.taxonomy.application.query.GetOccupationHandler;
import org.jobsite.taxonomy.application.query.GetReferenceListHandler;
import org.jobsite.taxonomy.application.query.GetReleaseHandler;
import org.jobsite.taxonomy.application.query.GetSkillHandler;
import org.jobsite.taxonomy.application.query.GetTrainingProgramHandler;
import org.jobsite.taxonomy.application.query.ListReleasesHandler;
import org.jobsite.taxonomy.application.query.SearchOccupationsHandler;
import org.jobsite.taxonomy.application.query.SearchSkillsHandler;
import org.jobsite.taxonomy.application.query.SearchTrainingProgramsHandler;
import org.jobsite.taxonomy.application.query.TaxonomyReaderService;
import org.jobsite.taxonomy.contracts.api.TaxonomyAdministration;
import org.jobsite.taxonomy.contracts.api.TaxonomyReader;
import org.jobsite.taxonomy.domain.service.ChangeProposer;
import org.jobsite.taxonomy.domain.service.CsvImportPlanner;

/**
 * The single place BC-02's handlers are constructed (Foundations §5.6; test seam TS-2), plus the
 * module's exported {@link TaxonomyReader} and {@link TaxonomyAdministration}.
 */
public final class TaxonomyApplicationModule {

  /** BC-02's module id (folder {@code taxonomy}, schema {@code taxonomy}). */
  public static final ModuleId MODULE = new ModuleId("taxonomy");

  private TaxonomyApplicationModule() {}

  public static HandlerSet handlers(TaxonomyDependencies d) {
    TaxonomyReaderService reader = readerService(d);
    ChangeProposer proposer =
        new ChangeProposer(d.skills(), d.occupations(), d.trainingPrograms(), d.referenceLists());
    CsvImportPlanner planner =
        new CsvImportPlanner(
            proposer, d.skills(), d.occupations(), d.trainingPrograms(), d.referenceLists());
    List<QueryHandler<?, ?>> queries =
        List.of(
            new SearchSkillsHandler(reader),
            new SearchOccupationsHandler(reader),
            new SearchTrainingProgramsHandler(reader),
            new GetSkillHandler(reader),
            new GetOccupationHandler(reader),
            new GetTrainingProgramHandler(reader),
            new GetReferenceListHandler(reader),
            new GetReleaseHandler(d.releases()),
            new ListReleasesHandler(d.releases()),
            new GetCurrentChangeSetHandler(d.changeSets()),
            new ExportTaxonomyCsvHandler(
                d.skills(), d.occupations(), d.trainingPrograms(), d.referenceLists()),
            new CheckTaxonomyCsvHandler(d.changeSets(), planner));
    return new HandlerSet(
        MODULE,
        TaxonomyCommandHandlers.create(
            d.skills(),
            d.occupations(),
            d.trainingPrograms(),
            d.referenceLists(),
            d.changeSets(),
            d.releases(),
            d.clock(),
            d.ids(),
            d.events()),
        queries,
        List.of());
  }

  /** The reader over the published state (infrastructure exports it as the bean). */
  public static TaxonomyReader reader(TaxonomyDependencies d) {
    return readerService(d);
  }

  /** The administration API for BC-14 over the buses. */
  public static TaxonomyAdministration administration(CommandBus commands, QueryBus queries) {
    return new TaxonomyAdministrationService(commands, queries);
  }

  private static TaxonomyReaderService readerService(TaxonomyDependencies d) {
    return new TaxonomyReaderService(
        d.skills(), d.occupations(), d.trainingPrograms(), d.referenceLists(), d.releases());
  }
}
