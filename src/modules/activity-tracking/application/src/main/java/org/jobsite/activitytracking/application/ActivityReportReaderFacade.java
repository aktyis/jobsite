package org.jobsite.activitytracking.application;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import org.jobsite.activitytracking.application.query.CountByTypeAndTargetQuery;
import org.jobsite.activitytracking.application.query.CountByTypeQuery;
import org.jobsite.activitytracking.application.query.TopSearchesQuery;
import org.jobsite.activitytracking.contracts.api.ActivityReportReader;
import org.jobsite.activitytracking.contracts.api.TopSearch;
import org.jobsite.activitytracking.domain.model.ActivityType;
import org.jobsite.activitytracking.domain.model.TargetType;
import org.jobsite.buildingblocks.application.QueryBus;

/**
 * The published report reader over the query bus (K-47). Caller bugs (a period with {@code from >
 * to}, {@code limit < 1}, an unknown type name) throw {@link IllegalArgumentException} before the
 * bus (CX-05).
 */
final class ActivityReportReaderFacade implements ActivityReportReader {

  private final QueryBus bus;

  ActivityReportReaderFacade(QueryBus bus) {
    this.bus = Objects.requireNonNull(bus, "bus");
  }

  @Override
  public long countByType(String activityType, Instant from, Instant to) {
    ActivityType type = ActivityType.valueOf(activityType);
    requirePeriod(from, to);
    return bus.ask(new CountByTypeQuery(type, from, to)).value();
  }

  @Override
  public long countByTypeAndTarget(
      String activityType, String targetType, String targetId, Instant from, Instant to) {
    ActivityType type = ActivityType.valueOf(activityType);
    TargetType target = TargetType.valueOf(targetType);
    requirePeriod(from, to);
    return bus.ask(new CountByTypeAndTargetQuery(type, target, targetId, from, to)).value();
  }

  @Override
  public List<TopSearch> topSearches(Instant from, Instant to, int limit) {
    requirePeriod(from, to);
    if (limit < 1) {
      throw new IllegalArgumentException("limit must be >= 1, was " + limit);
    }
    return bus.ask(new TopSearchesQuery(from, to, limit)).value();
  }

  private static void requirePeriod(Instant from, Instant to) {
    Objects.requireNonNull(from, "from");
    Objects.requireNonNull(to, "to");
    if (from.isAfter(to)) {
      throw new IllegalArgumentException("from must not be after to");
    }
  }
}
