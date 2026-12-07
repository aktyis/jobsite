package org.jobsite.taxonomy.application.query;

import java.util.List;
import java.util.Objects;
import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.taxonomy.domain.model.TaxonomyChangeSet;
import org.jobsite.taxonomy.domain.repository.TaxonomyChangeSetRepository;
import org.jobsite.taxonomy.domain.service.CsvDocument;
import org.jobsite.taxonomy.domain.service.CsvImportPlanner;
import org.jobsite.taxonomy.domain.service.TaxonomyCsvParser;

/** {@link CheckTaxonomyCsv}: the same parse and plan as the import, without recording anything. */
public final class CheckTaxonomyCsvHandler
    implements QueryHandler<CheckTaxonomyCsv, List<ImportRowError>> {

  private final TaxonomyChangeSetRepository changeSets;
  private final CsvImportPlanner planner;
  private final TaxonomyCsvParser parser = new TaxonomyCsvParser();

  public CheckTaxonomyCsvHandler(TaxonomyChangeSetRepository changeSets, CsvImportPlanner planner) {
    this.changeSets = Objects.requireNonNull(changeSets, "changeSets");
    this.planner = Objects.requireNonNull(planner, "planner");
  }

  @Override
  public Class<CheckTaxonomyCsv> queryType() {
    return CheckTaxonomyCsv.class;
  }

  @Override
  public Result<List<ImportRowError>> handle(CheckTaxonomyCsv query) {
    Result<CsvDocument> doc = parser.parse(query.csv());
    if (doc.isFailure()) {
      return Result.success(List.of(new ImportRowError(0, "", doc.error().code())));
    }
    var draft = changeSets.findOpen().map(TaxonomyChangeSet::pendingProposals).orElse(List.of());
    return Result.success(
        planner
            .plan(
                ContractViews.toDomain(query.type()),
                ContractViews.toDomain(query.key()),
                doc.value(),
                draft)
            .errors()
            .stream()
            .map(e -> new ImportRowError(e.row(), e.code(), e.errorCode()))
            .toList());
  }
}
