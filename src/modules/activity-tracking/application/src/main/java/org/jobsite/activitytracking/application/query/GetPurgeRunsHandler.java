package org.jobsite.activitytracking.application.query;

import java.util.List;
import java.util.Objects;
import org.jobsite.activitytracking.contracts.api.PurgeRunView;
import org.jobsite.activitytracking.domain.model.ActivityTrackingErrors;
import org.jobsite.activitytracking.domain.repository.PurgeRunRepository;
import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.buildingblocks.domain.Result;

/** Reads the purge-run log, newest first. */
public final class GetPurgeRunsHandler
    implements QueryHandler<GetPurgeRunsQuery, List<PurgeRunView>> {

  public static final int MAX_LIMIT = 500;

  private final PurgeRunRepository runs;

  public GetPurgeRunsHandler(PurgeRunRepository runs) {
    this.runs = Objects.requireNonNull(runs, "runs");
  }

  @Override
  public Class<GetPurgeRunsQuery> queryType() {
    return GetPurgeRunsQuery.class;
  }

  @Override
  public Result<List<PurgeRunView>> handle(GetPurgeRunsQuery query) {
    if (query.limit() < 1 || query.limit() > MAX_LIMIT) {
      return Result.failure(ActivityTrackingErrors.invalidLimit(query.limit(), 1, MAX_LIMIT));
    }
    return Result.success(runs.findRecent(query.limit()).stream().map(PurgeRunViews::of).toList());
  }
}
