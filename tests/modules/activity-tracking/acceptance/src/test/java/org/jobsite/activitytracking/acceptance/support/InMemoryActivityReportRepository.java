package org.jobsite.activitytracking.acceptance.support;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.jobsite.activitytracking.domain.model.ActivityRecord;
import org.jobsite.activitytracking.domain.model.ActivityType;
import org.jobsite.activitytracking.domain.model.SearchCount;
import org.jobsite.activitytracking.domain.model.TargetType;
import org.jobsite.activitytracking.domain.repository.ActivityReportRepository;

/**
 * Read side over the same rows as {@link InMemoryActivityRecordRepository}. Periods are closed
 * intervals {@code [from, to]}; the tests keep away from the boundaries (the SQL side is checked by
 * the integration tests).
 */
public final class InMemoryActivityReportRepository implements ActivityReportRepository {

  private final InMemoryActivityRecordRepository records;

  public InMemoryActivityReportRepository(InMemoryActivityRecordRepository records) {
    this.records = records;
  }

  private static boolean inPeriod(ActivityRecord r, Instant from, Instant to) {
    return !r.occurredAt().isBefore(from) && !r.occurredAt().isAfter(to);
  }

  @Override
  public long countByType(ActivityType type, Instant from, Instant to) {
    return records.all().stream()
        .filter(r -> r.activityType() == type && inPeriod(r, from, to))
        .count();
  }

  @Override
  public long countByTypeAndTarget(
      ActivityType type, TargetType targetType, String targetId, Instant from, Instant to) {
    return records.all().stream()
        .filter(r -> r.activityType() == type && inPeriod(r, from, to))
        .filter(r ->
            r.target() != null
                && r.target().type() == targetType
                && r.target().id().equals(targetId))
        .count();
  }

  @Override
  public List<SearchCount> topSearches(Instant from, Instant to, int limit) {
    Map<String, Long> counts = new TreeMap<>();
    records.all().stream()
        .filter(r -> r.activityType() == ActivityType.JOB_SEARCHED && inPeriod(r, from, to))
        .map(r -> r.details().get("keywords"))
        .filter(k -> k != null && !k.isBlank())
        .forEach(k -> counts.merge(k, 1L, Long::sum));
    return counts.entrySet().stream()
        .map(e -> new SearchCount(e.getKey(), e.getValue()))
        .sorted(
            Comparator.comparingLong(SearchCount::count)
                .reversed()
                .thenComparing(SearchCount::normalizedQuery))
        .limit(limit)
        .toList();
  }
}
