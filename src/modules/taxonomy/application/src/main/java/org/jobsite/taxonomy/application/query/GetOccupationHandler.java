package org.jobsite.taxonomy.application.query;

import java.util.Objects;
import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.taxonomy.contracts.api.OccupationView;
import org.jobsite.taxonomy.domain.model.ItemCodes;
import org.jobsite.taxonomy.domain.model.TaxonomyErrors;

/** {@link GetOccupation}; unknown or malformed code → {@code TAXONOMY_ITEM_NOT_FOUND}. */
public final class GetOccupationHandler implements QueryHandler<GetOccupation, OccupationView> {

  private final TaxonomyReaderService reader;

  public GetOccupationHandler(TaxonomyReaderService reader) {
    this.reader = Objects.requireNonNull(reader, "reader");
  }

  @Override
  public Class<GetOccupation> queryType() {
    return GetOccupation.class;
  }

  @Override
  public Result<OccupationView> handle(GetOccupation query) {
    var code = ItemCodes.occupation(query.code());
    return code.isSuccess()
        ? reader
            .findOccupation(code.value())
            .map(Result::success)
            .orElseGet(() -> Result.failure(TaxonomyErrors.itemNotFound()))
        : Result.failure(TaxonomyErrors.itemNotFound());
  }
}
