package org.jobsite.taxonomy.application.query;

import java.util.List;
import java.util.Objects;
import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.taxonomy.contracts.api.TrainingProgramView;

/** {@link SearchTrainingPrograms}. */
public final class SearchTrainingProgramsHandler
    implements QueryHandler<SearchTrainingPrograms, List<TrainingProgramView>> {

  private final TaxonomyReaderService reader;

  public SearchTrainingProgramsHandler(TaxonomyReaderService reader) {
    this.reader = Objects.requireNonNull(reader, "reader");
  }

  @Override
  public Class<SearchTrainingPrograms> queryType() {
    return SearchTrainingPrograms.class;
  }

  @Override
  public Result<List<TrainingProgramView>> handle(SearchTrainingPrograms query) {
    return SearchText.check(query.q(), query.lang())
        .map(q ->
            reader.searchTrainingPrograms(q, query.lang(), query.limit(), query.includeRetired()));
  }
}
