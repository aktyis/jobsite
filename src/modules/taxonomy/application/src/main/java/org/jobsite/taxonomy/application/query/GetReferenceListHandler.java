package org.jobsite.taxonomy.application.query;

import java.util.Objects;
import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.taxonomy.contracts.api.ReferenceListView;
import org.jobsite.taxonomy.domain.model.TaxonomyErrors;

/** {@link GetReferenceList}; a missing key → {@code TAXONOMY_REFERENCE_LIST_NOT_FOUND}. */
public final class GetReferenceListHandler
    implements QueryHandler<GetReferenceList, ReferenceListView> {

  private final TaxonomyReaderService reader;

  public GetReferenceListHandler(TaxonomyReaderService reader) {
    this.reader = Objects.requireNonNull(reader, "reader");
  }

  @Override
  public Class<GetReferenceList> queryType() {
    return GetReferenceList.class;
  }

  @Override
  public Result<ReferenceListView> handle(GetReferenceList query) {
    return reader
        .referenceList(query.key(), query.includeRetired())
        .map(Result::success)
        .orElseGet(() -> Result.failure(TaxonomyErrors.referenceListNotFound()));
  }
}
