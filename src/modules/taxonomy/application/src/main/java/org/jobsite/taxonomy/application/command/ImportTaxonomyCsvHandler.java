package org.jobsite.taxonomy.application.command;

import java.time.Clock;
import java.util.List;
import java.util.Objects;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.IdGenerator;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.taxonomy.application.query.ContractViews;
import org.jobsite.taxonomy.application.query.ImportRowError;
import org.jobsite.taxonomy.domain.model.ChangeSetId;
import org.jobsite.taxonomy.domain.model.Proposal;
import org.jobsite.taxonomy.domain.model.ProposedChangeId;
import org.jobsite.taxonomy.domain.model.TaxonomyChangeSet;
import org.jobsite.taxonomy.domain.model.TaxonomyErrors;
import org.jobsite.taxonomy.domain.model.TaxonomyWriteConflictException;
import org.jobsite.taxonomy.domain.repository.TaxonomyChangeSetRepository;
import org.jobsite.taxonomy.domain.service.CsvDocument;
import org.jobsite.taxonomy.domain.service.CsvImportPlan;
import org.jobsite.taxonomy.domain.service.CsvImportPlanner;
import org.jobsite.taxonomy.domain.service.TaxonomyCsvParser;

/**
 * {@link ImportTaxonomyCsvCommand} (BC-02 §10, INV-BC02-12): parse (5 MB / 10,000 rows), plan every
 * row like the matching propose command, and record all proposals only if no row failed.
 */
public final class ImportTaxonomyCsvHandler
    implements CommandHandler<ImportTaxonomyCsvCommand, ImportReport> {

  private final Drafting drafting;
  private final TaxonomyChangeSetRepository changeSets;
  private final CsvImportPlanner planner;
  private final Clock clock;
  private final IdGenerator ids;
  private final TaxonomyCsvParser parser = new TaxonomyCsvParser();

  ImportTaxonomyCsvHandler(
      Drafting drafting,
      TaxonomyChangeSetRepository changeSets,
      CsvImportPlanner planner,
      Clock clock,
      IdGenerator ids) {
    this.drafting = Objects.requireNonNull(drafting, "drafting");
    this.changeSets = Objects.requireNonNull(changeSets, "changeSets");
    this.planner = Objects.requireNonNull(planner, "planner");
    this.clock = Objects.requireNonNull(clock, "clock");
    this.ids = Objects.requireNonNull(ids, "ids");
  }

  @Override
  public Class<ImportTaxonomyCsvCommand> commandType() {
    return ImportTaxonomyCsvCommand.class;
  }

  @Override
  public Result<ImportReport> handle(ImportTaxonomyCsvCommand c) {
    Result<Void> allowed = drafting.authorize(c.actor());
    if (allowed.isFailure()) {
      return Result.failure(allowed.error());
    }
    if (c.csv() == null) {
      return rejectFile(TaxonomyErrors.csvInvalid(1));
    }
    Result<CsvDocument> doc = parser.parse(c.csv());
    if (doc.isFailure()) {
      return TaxonomyErrors.CSV_INVALID.equals(doc.error().code())
          ? rejectFile(doc.error())
          : Result.failure(doc.error());
    }
    var open = changeSets.findOpen();
    List<Proposal> draft = open.map(TaxonomyChangeSet::pendingProposals).orElse(List.of());
    CsvImportPlan plan =
        planner.plan(
            ContractViews.toDomain(c.type()), ContractViews.toDomain(c.key()), doc.value(), draft);
    if (!plan.valid()) {
      ImportRejections.report(
          plan.errors().stream()
              .map(e -> new ImportRowError(e.row(), e.code(), e.errorCode()))
              .toList());
      return Result.failure(TaxonomyErrors.csvInvalid(plan.errors().size()));
    }
    if (plan.proposals().isEmpty()) {
      return Result.success(new ImportReport(0));
    }
    TaxonomyChangeSet changeSet =
        open.orElseGet(() -> TaxonomyChangeSet.open(ChangeSetId.newId(ids), clock.instant()));
    for (Proposal p : plan.proposals()) {
      var recorded =
          changeSet.propose(
              ProposedChangeId.newId(ids), p, c.actor().userAccountId(), clock.instant());
      if (recorded.isFailure()) {
        throw new IllegalStateException("planned proposal rejected: " + recorded.error().code());
      }
    }
    try {
      changeSets.save(changeSet);
    } catch (TaxonomyWriteConflictException e) {
      return Result.failure(TaxonomyErrors.concurrentChange());
    }
    return Result.success(new ImportReport(plan.proposals().size()));
  }

  /** A file-level rejection: one row error with row 0 (Q-BC02-T01). */
  private static Result<ImportReport> rejectFile(Error error) {
    ImportRejections.report(List.of(new ImportRowError(0, "", error.code())));
    return Result.failure(error);
  }
}
