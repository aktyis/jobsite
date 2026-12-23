package org.jobsite.backoffice.infrastructure.adapter;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import org.jobsite.activitytracking.contracts.api.ActivityReportReader;
import org.jobsite.activitytracking.contracts.api.PurgeRunReader;
import org.jobsite.backoffice.domain.model.PurgeRunRow;
import org.jobsite.backoffice.domain.model.TopSearchRow;
import org.jobsite.backoffice.domain.port.ActivityReportPort;
import org.jobsite.buildingblocks.domain.Result;
import org.springframework.beans.factory.ObjectProvider;

/** BC-10 activity counts and purge runs (package 9.2). */
public final class ActivityReportPortAdapter implements ActivityReportPort {

  private final ObjectProvider<ActivityReportReader> activity;
  private final ObjectProvider<PurgeRunReader> purges;

  public ActivityReportPortAdapter(
      ObjectProvider<ActivityReportReader> activity, ObjectProvider<PurgeRunReader> purges) {
    this.activity = Objects.requireNonNull(activity, "activity");
    this.purges = Objects.requireNonNull(purges, "purges");
  }

  private static final String OWNER = "activity-tracking";

  @Override
  public Result<Long> countByType(String activityType, Instant from, Instant to) {
    return Upstream.read(OWNER, () -> Upstream.get(activity).countByType(activityType, from, to));
  }

  @Override
  public Result<List<TopSearchRow>> topSearches(Instant from, Instant to, int limit) {
    return Upstream.read(
        OWNER,
        () ->
            Upstream.get(activity).topSearches(from, to, limit).stream()
                .map(t -> new TopSearchRow(t.normalizedQuery(), t.count()))
                .toList());
  }

  @Override
  public Result<List<PurgeRunRow>> recentPurgeRuns(int limit) {
    return Upstream.read(
        OWNER,
        () ->
            Upstream.get(purges).recentRuns(limit).stream()
                .map(r ->
                    new PurgeRunRow(
                        r.runId(), r.startedAt(), r.finishedAt(), r.status(), r.totalDeleted()))
                .toList());
  }
}
