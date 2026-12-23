package org.jobsite.backoffice.acceptance.support;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.jobsite.backoffice.domain.model.PurgeRunRow;
import org.jobsite.backoffice.domain.model.TopSearchRow;
import org.jobsite.backoffice.domain.port.ActivityReportPort;
import org.jobsite.buildingblocks.domain.Result;

/** BC-10 {@code ActivityReportReader} and {@code PurgeRunReader} as seen by BC-14. */
public final class FakeActivityReportPort extends FakePort implements ActivityReportPort {

  private final Map<String, Long> counts = new HashMap<>();
  private List<TopSearchRow> topSearches = List.of();
  private List<PurgeRunRow> purgeRuns = List.of();

  FakeActivityReportPort(CallLog log) {
    super("activityReports", log);
  }

  public void count(String activityType, long count) {
    counts.put(activityType, count);
  }

  public void topSearches(List<TopSearchRow> rows) {
    this.topSearches = List.copyOf(rows);
  }

  public void purgeRuns(List<PurgeRunRow> rows) {
    this.purgeRuns = List.copyOf(rows);
  }

  @Override
  public Result<Long> countByType(String activityType, Instant from, Instant to) {
    return call(
        "countByType",
        activityType,
        () -> counts.getOrDefault(activityType, 0L),
        activityType,
        from,
        to);
  }

  @Override
  public Result<List<TopSearchRow>> topSearches(Instant from, Instant to, int limit) {
    return call("topSearches", "*", () -> topSearches, from, to, limit);
  }

  @Override
  public Result<List<PurgeRunRow>> recentPurgeRuns(int limit) {
    return call("recentPurgeRuns", "*", () -> purgeRuns, limit);
  }
}
