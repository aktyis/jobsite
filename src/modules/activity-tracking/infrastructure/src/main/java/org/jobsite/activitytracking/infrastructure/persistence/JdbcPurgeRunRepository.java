package org.jobsite.activitytracking.infrastructure.persistence;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;
import org.jobsite.activitytracking.domain.model.ActivityType;
import org.jobsite.activitytracking.domain.model.PurgeRun;
import org.jobsite.activitytracking.domain.model.PurgeRunStatus;
import org.jobsite.activitytracking.domain.repository.PurgeRunRepository;
import org.springframework.jdbc.core.simple.JdbcClient;

/** {@link PurgeRunRepository} on plain JDBC; the counts live in a jsonb column. */
public final class JdbcPurgeRunRepository implements PurgeRunRepository {

  private static final String COLUMNS =
      "id, started_at, finished_at, status, deleted_counts::text AS counts, error";

  private final JdbcClient jdbc;
  private final ObjectMapper json;

  public JdbcPurgeRunRepository(JdbcClient jdbc, ObjectMapper json) {
    this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
    this.json = Objects.requireNonNull(json, "json");
  }

  @Override
  public void save(PurgeRun run) {
    Map<String, Long> counts = new TreeMap<>();
    run.deletedCounts().forEach((type, n) -> counts.put(type.name(), n));
    jdbc.sql(
            "INSERT INTO activity_tracking.purge_run (id, started_at, finished_at, status,"
                + " deleted_counts, total_deleted, error) VALUES (:id, :started, :finished, :status,"
                + " CAST(:counts AS jsonb), :total, :error) ON CONFLICT (id) DO UPDATE SET"
                + " finished_at = EXCLUDED.finished_at, status = EXCLUDED.status, deleted_counts ="
                + " EXCLUDED.deleted_counts, total_deleted = EXCLUDED.total_deleted, error ="
                + " EXCLUDED.error")
        .param("id", run.runId())
        .param("started", Timestamp.from(run.startedAt()))
        .param("finished", run.finishedAt() == null ? null : Timestamp.from(run.finishedAt()))
        .param("status", run.status().name())
        .param("counts", Json.write(json, counts))
        .param("total", run.totalDeleted())
        .param("error", run.error())
        .update();
  }

  @Override
  public Optional<PurgeRun> find(UUID runId) {
    return jdbc.sql("SELECT " + COLUMNS + " FROM activity_tracking.purge_run WHERE id = :id")
        .param("id", runId)
        .query(this::map)
        .optional();
  }

  @Override
  public List<PurgeRun> findRecent(int limit) {
    return jdbc.sql(
            "SELECT "
                + COLUMNS
                + " FROM activity_tracking.purge_run ORDER BY started_at DESC LIMIT :limit")
        .param("limit", limit)
        .query(this::map)
        .list();
  }

  private PurgeRun map(ResultSet rs, int row) throws SQLException {
    Map<ActivityType, Long> counts = new java.util.EnumMap<>(ActivityType.class);
    Json.readCounts(json, rs.getString("counts"))
        .forEach((type, n) -> counts.put(ActivityType.valueOf(type), n));
    return new PurgeRun(
        rs.getObject("id", UUID.class),
        rs.getTimestamp("started_at").toInstant(),
        instant(rs.getTimestamp("finished_at")),
        counts,
        PurgeRunStatus.valueOf(rs.getString("status")),
        rs.getString("error"));
  }

  private static Instant instant(Timestamp t) {
    return t == null ? null : t.toInstant();
  }
}
