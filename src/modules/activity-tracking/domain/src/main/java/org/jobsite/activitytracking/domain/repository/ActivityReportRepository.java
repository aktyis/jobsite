package org.jobsite.activitytracking.domain.repository;

import java.time.Instant;
import java.util.List;
import org.jobsite.activitytracking.domain.model.ActivityType;
import org.jobsite.activitytracking.domain.model.SearchCount;
import org.jobsite.activitytracking.domain.model.TargetType;

/** Read side for the activity reports. */
public interface ActivityReportRepository {

  long countByType(ActivityType type, Instant from, Instant to);

  long countByTypeAndTarget(
      ActivityType type, TargetType targetType, String targetId, Instant from, Instant to);

  /**
   * Top normalised keywords of {@code JOB_SEARCHED} records, count descending, keyword ascending.
   */
  List<SearchCount> topSearches(Instant from, Instant to, int limit);
}
