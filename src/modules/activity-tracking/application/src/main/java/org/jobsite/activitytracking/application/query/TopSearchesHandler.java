package org.jobsite.activitytracking.application.query;

import java.util.List;
import java.util.Objects;
import org.jobsite.activitytracking.contracts.api.TopSearch;
import org.jobsite.activitytracking.domain.repository.ActivityReportRepository;
import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.buildingblocks.domain.Result;

/** Top searches by count descending, keyword ascending. */
public final class TopSearchesHandler implements QueryHandler<TopSearchesQuery, List<TopSearch>> {

  private final ActivityReportRepository reports;

  public TopSearchesHandler(ActivityReportRepository reports) {
    this.reports = Objects.requireNonNull(reports, "reports");
  }

  @Override
  public Class<TopSearchesQuery> queryType() {
    return TopSearchesQuery.class;
  }

  @Override
  public Result<List<TopSearch>> handle(TopSearchesQuery query) {
    return Result.success(
        reports.topSearches(query.from(), query.to(), query.limit()).stream()
            .map(c -> new TopSearch(c.normalizedQuery(), c.count()))
            .toList());
  }
}
