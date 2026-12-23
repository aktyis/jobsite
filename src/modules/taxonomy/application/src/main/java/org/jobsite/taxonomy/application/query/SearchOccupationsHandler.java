package org.jobsite.taxonomy.application.query;

import java.util.List;
import java.util.Objects;
import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.taxonomy.contracts.api.OccupationView;

/** {@link SearchOccupations}. */
public final class SearchOccupationsHandler
    implements QueryHandler<SearchOccupations, List<OccupationView>> {

  private final TaxonomyReaderService reader;

  public SearchOccupationsHandler(TaxonomyReaderService reader) {
    this.reader = Objects.requireNonNull(reader, "reader");
  }

  @Override
  public Class<SearchOccupations> queryType() {
    return SearchOccupations.class;
  }

  @Override
  public Result<List<OccupationView>> handle(SearchOccupations query) {
    return SearchText.check(query.q(), query.lang())
        .map(q ->
            reader.searchOccupations(
                q, query.lang(), query.limit(), query.includeRetired(), query.parent()));
  }
}
