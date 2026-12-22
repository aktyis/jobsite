package org.jobsite.activitytracking.application;

import java.util.List;
import java.util.Objects;
import org.jobsite.activitytracking.application.query.GetPurgeRunsHandler;
import org.jobsite.activitytracking.application.query.GetPurgeRunsQuery;
import org.jobsite.activitytracking.contracts.api.PurgeRunReader;
import org.jobsite.activitytracking.contracts.api.PurgeRunView;
import org.jobsite.buildingblocks.application.QueryBus;

/** The published purge-run reader over the query bus; a limit outside 1 to 500 throws. */
final class PurgeRunReaderFacade implements PurgeRunReader {

  private final QueryBus bus;

  PurgeRunReaderFacade(QueryBus bus) {
    this.bus = Objects.requireNonNull(bus, "bus");
  }

  @Override
  public List<PurgeRunView> recentRuns(int limit) {
    if (limit < 1 || limit > GetPurgeRunsHandler.MAX_LIMIT) {
      throw new IllegalArgumentException(
          "limit must be 1 to " + GetPurgeRunsHandler.MAX_LIMIT + ", was " + limit);
    }
    return bus.ask(new GetPurgeRunsQuery(limit)).value();
  }
}
