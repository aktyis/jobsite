package org.jobsite.activitytracking.application.query;

import java.util.Objects;
import org.jobsite.activitytracking.domain.repository.ActivityReportRepository;
import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.buildingblocks.domain.Result;

/** Counts activities of a type. */
public final class CountByTypeHandler implements QueryHandler<CountByTypeQuery, Long> {

  private final ActivityReportRepository reports;

  public CountByTypeHandler(ActivityReportRepository reports) {
    this.reports = Objects.requireNonNull(reports, "reports");
  }

  @Override
  public Class<CountByTypeQuery> queryType() {
    return CountByTypeQuery.class;
  }

  @Override
  public Result<Long> handle(CountByTypeQuery query) {
    return Result.success(reports.countByType(query.type(), query.from(), query.to()));
  }
}
