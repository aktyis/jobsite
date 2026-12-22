package org.jobsite.activitytracking.infrastructure.persistence;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import org.jobsite.activitytracking.domain.model.ActivityType;
import org.jobsite.activitytracking.domain.model.SearchCount;
import org.jobsite.activitytracking.domain.model.TargetType;
import org.jobsite.activitytracking.domain.repository.ActivityReportRepository;
import org.springframework.jdbc.core.simple.JdbcClient;

/** {@link ActivityReportRepository} on plain JDBC; periods are closed intervals. */
public final class JdbcActivityReportRepository implements ActivityReportRepository {

  private final JdbcClient jdbc;

  public JdbcActivityReportRepository(JdbcClient jdbc) {
    this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
  }

  @Override
  public long countByType(ActivityType type, Instant from, Instant to) {
    return jdbc.sql(
            "SELECT count(*) FROM activity_tracking.activity_record WHERE activity_type = :type"
                + " AND occurred_at >= :from AND occurred_at <= :to")
        .param("type", type.name())
        .param("from", Timestamp.from(from))
        .param("to", Timestamp.from(to))
        .query(Long.class)
        .single();
  }

  @Override
  public long countByTypeAndTarget(
      ActivityType type, TargetType targetType, String targetId, Instant from, Instant to) {
    return jdbc.sql(
            "SELECT count(*) FROM activity_tracking.activity_record WHERE activity_type = :type"
                + " AND target_type = :targetType AND target_id = :targetId AND occurred_at >="
                + " :from AND occurred_at <= :to")
        .param("type", type.name())
        .param("targetType", targetType.name())
        .param("targetId", targetId)
        .param("from", Timestamp.from(from))
        .param("to", Timestamp.from(to))
        .query(Long.class)
        .single();
  }

  @Override
  public List<SearchCount> topSearches(Instant from, Instant to, int limit) {
    return jdbc.sql(
            "SELECT query, count(*) AS total FROM (SELECT details->>'keywords' AS query FROM"
                + " activity_tracking.activity_record WHERE activity_type = 'JOB_SEARCHED' AND"
                + " occurred_at >= :from AND occurred_at <= :to) AS searches WHERE query IS NOT NULL"
                + " AND query <> '' GROUP BY query ORDER BY total DESC, query COLLATE \"C\" ASC"
                + " LIMIT :limit")
        .param("from", Timestamp.from(from))
        .param("to", Timestamp.from(to))
        .param("limit", limit)
        .query((rs, n) -> new SearchCount(rs.getString("query"), rs.getLong("total")))
        .list();
  }
}
