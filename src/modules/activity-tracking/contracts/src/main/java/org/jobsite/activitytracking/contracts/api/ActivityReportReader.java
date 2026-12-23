package org.jobsite.activitytracking.contracts.api;

import java.time.Instant;
import java.util.List;

/**
 * Activity counts for BC-14 FR-46 reports, and per-posting view/save counts for the
 * front-end-composed employer dashboard (G-XQ-35).
 */
public interface ActivityReportReader {

  /**
   * Number of activity records of one type in a period.
   *
   * @param activityType {@code ActivityType} name
   * @param from start of the period
   * @param to end of the period, not before {@code from}
   */
  long countByType(String activityType, Instant from, Instant to);

  /**
   * Number of activity records of one type about one target in a period.
   *
   * @param activityType {@code ActivityType} name
   * @param targetType {@code TargetType} name
   * @param targetId the target id
   * @param from start of the period
   * @param to end of the period, not before {@code from}
   */
  long countByTypeAndTarget(
      String activityType, String targetType, String targetId, Instant from, Instant to);

  /**
   * The most frequent normalised search queries in a period.
   *
   * @param from start of the period
   * @param to end of the period, not before {@code from}
   * @param limit maximum number of entries
   */
  List<TopSearch> topSearches(Instant from, Instant to, int limit);
}
