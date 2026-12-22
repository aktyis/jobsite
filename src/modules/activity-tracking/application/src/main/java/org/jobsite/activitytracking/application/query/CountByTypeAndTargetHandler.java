package org.jobsite.activitytracking.application.query;

import java.util.Objects;
import org.jobsite.activitytracking.domain.repository.ActivityReportRepository;
import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.buildingblocks.domain.Result;

/** Counts activities of a type on one target (per-posting views and saves, G-XQ-35). */
public final class CountByTypeAndTargetHandler
    implements QueryHandler<CountByTypeAndTargetQuery, Long> {

  private final ActivityReportRepository reports;

  public CountByTypeAndTargetHandler(ActivityReportRepository reports) {
    this.reports = Objects.requireNonNull(reports, "reports");
  }

  @Override
  public Class<CountByTypeAndTargetQuery> queryType() {
    return CountByTypeAndTargetQuery.class;
  }

  @Override
  public Result<Long> handle(CountByTypeAndTargetQuery query) {
    return Result.success(
        reports.countByTypeAndTarget(
            query.type(), query.targetType(), query.targetId(), query.from(), query.to()));
  }
}
