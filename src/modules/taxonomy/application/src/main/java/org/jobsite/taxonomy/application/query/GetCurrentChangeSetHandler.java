package org.jobsite.taxonomy.application.query;

import java.util.List;
import java.util.Objects;
import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.taxonomy.contracts.api.ChangeSetView;
import org.jobsite.taxonomy.domain.repository.TaxonomyChangeSetRepository;

/** {@link GetCurrentChangeSet}. */
public final class GetCurrentChangeSetHandler
    implements QueryHandler<GetCurrentChangeSet, ChangeSetView> {

  private final TaxonomyChangeSetRepository changeSets;

  public GetCurrentChangeSetHandler(TaxonomyChangeSetRepository changeSets) {
    this.changeSets = Objects.requireNonNull(changeSets, "changeSets");
  }

  @Override
  public Class<GetCurrentChangeSet> queryType() {
    return GetCurrentChangeSet.class;
  }

  @Override
  public Result<ChangeSetView> handle(GetCurrentChangeSet query) {
    return Result.success(
        changeSets
            .findOpen()
            .map(ContractViews::changeSet)
            .orElseGet(() -> new ChangeSetView(null, List.of())));
  }
}
