package org.jobsite.cvjobanalysis.application.query;

import java.util.Objects;
import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.cvjobanalysis.domain.model.ExpandedQuery;
import org.jobsite.cvjobanalysis.domain.service.QueryUnderstanding;
import org.jobsite.cvjobanalysis.domain.service.SkillNormalizer;

/** Read-only query expansion behind the QueryUnderstanding facade. */
public final class ExpandQueryHandler implements QueryHandler<ExpandQuery, ExpandedQuery> {

  private final QueryUnderstanding understanding;

  public ExpandQueryHandler(QueryDependencies d) {
    Objects.requireNonNull(d, "d");
    this.understanding =
        new QueryUnderstanding(
            new SkillNormalizer(d.taxonomy(), d.similarity()),
            d.taxonomy(),
            d.translator(),
            d.similarity());
  }

  @Override
  public Class<ExpandQuery> queryType() {
    return ExpandQuery.class;
  }

  @Override
  public Result<ExpandedQuery> handle(ExpandQuery q) {
    return understanding.expand(q.text(), q.language());
  }
}
