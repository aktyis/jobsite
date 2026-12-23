package org.jobsite.taxonomy.application.query;

import java.util.List;
import java.util.Objects;
import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.taxonomy.contracts.api.SkillSearchOptions;
import org.jobsite.taxonomy.contracts.api.SkillView;

/** {@link SearchSkills}: validated text, then the reader (ACTIVE only by default). */
public final class SearchSkillsHandler implements QueryHandler<SearchSkills, List<SkillView>> {

  private final TaxonomyReaderService reader;

  public SearchSkillsHandler(TaxonomyReaderService reader) {
    this.reader = Objects.requireNonNull(reader, "reader");
  }

  @Override
  public Class<SearchSkills> queryType() {
    return SearchSkills.class;
  }

  @Override
  public Result<List<SkillView>> handle(SearchSkills query) {
    return SearchText.check(query.q(), query.lang())
        .map(q ->
            reader.searchSkills(
                q,
                query.lang(),
                new SkillSearchOptions(query.limit(), query.includeRetired(), query.type())));
  }
}
