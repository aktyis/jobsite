package org.jobsite.partnerintegration.application.query;

import java.util.Objects;
import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.partnerintegration.domain.model.ImportRun;
import org.jobsite.partnerintegration.domain.model.PartnerIntegrationErrors;
import org.jobsite.partnerintegration.domain.model.PartnerJobSite;
import org.jobsite.partnerintegration.domain.repository.ImportRunRepository;
import org.jobsite.partnerintegration.domain.repository.PartnerJobSiteRepository;

/** A run of the partner; a run of another partner is IMPORT_RUN_NOT_FOUND. */
public final class GetImportRunHandler implements QueryHandler<GetImportRunQuery, ImportRunView> {

  private final PartnerJobSiteRepository partners;
  private final ImportRunRepository runs;

  public GetImportRunHandler(PartnerJobSiteRepository partners, ImportRunRepository runs) {
    this.partners = Objects.requireNonNull(partners, "partners");
    this.runs = Objects.requireNonNull(runs, "runs");
  }

  @Override
  public Class<GetImportRunQuery> queryType() {
    return GetImportRunQuery.class;
  }

  @Override
  public Result<ImportRunView> handle(GetImportRunQuery q) {
    Result<PartnerJobSite> loaded = PartnerQueryAccess.loadFor(partners, q.partnerId(), q.actor());
    if (loaded.isFailure()) {
      return Result.failure(loaded.error());
    }
    ImportRun run = runs.find(q.partnerId(), q.importRunId()).orElse(null);
    if (run == null) {
      return Result.failure(PartnerIntegrationErrors.importRunNotFound());
    }
    return Result.success(
        new ImportRunView(
            run.id(),
            run.status().name(),
            run.ignoreUnchangedHash(),
            run.totalRows(),
            run.accepted(),
            run.rejected(),
            run.unchanged(),
            run.queuedAt(),
            run.startedAt(),
            run.finishedAt(),
            run.rowErrors().stream()
                .map(e -> new RowErrorView(e.rowNumber(), e.code(), e.field(), e.message()))
                .toList()));
  }
}
