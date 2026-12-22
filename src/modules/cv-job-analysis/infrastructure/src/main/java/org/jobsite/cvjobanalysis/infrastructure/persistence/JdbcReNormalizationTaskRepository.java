package org.jobsite.cvjobanalysis.infrastructure.persistence;

import static org.jobsite.cvjobanalysis.infrastructure.persistence.Sql.T;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.TaxonomyVersion;
import org.jobsite.cvjobanalysis.domain.model.ReNormalizationTask;
import org.jobsite.cvjobanalysis.domain.model.TaskTargetType;
import org.jobsite.cvjobanalysis.domain.repository.ReNormalizationTaskRepository;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * The re-normalization queue (Q-BC09-P09): one PENDING / DONE / FAILED row per (target, version).
 */
public final class JdbcReNormalizationTaskRepository implements ReNormalizationTaskRepository {

  private static final String SELECT =
      "SELECT id, target_type, target_id, taxonomy_version, attempts FROM "
          + T
          + "renormalization_task ";

  private final JdbcClient jdbc;

  public JdbcReNormalizationTaskRepository(JdbcClient jdbc) {
    this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
  }

  @Override
  public int enqueue(List<ReNormalizationTask> tasks) {
    int inserted = 0;
    for (ReNormalizationTask t : tasks) {
      inserted +=
          jdbc.sql(
                  "INSERT INTO "
                      + T
                      + "renormalization_task (id, target_type, target_id, taxonomy_version,"
                      + " status, attempts, created_at) VALUES (:id, :type, :target, :version,"
                      + " 'PENDING', 0, now()) ON CONFLICT DO NOTHING")
              .param("id", t.id())
              .param("type", t.targetType().name())
              .param("target", t.targetId())
              .param("version", t.taxonomyVersion().value())
              .update();
    }
    return inserted;
  }

  @Override
  public List<ReNormalizationTask> fetchPending(int limit) {
    return jdbc.sql(SELECT + "WHERE status = 'PENDING' ORDER BY created_at, id LIMIT :limit")
        .param("limit", limit)
        .query((rs, n) -> map(rs))
        .list();
  }

  @Override
  public Optional<ReNormalizationTask> findById(UUID id) {
    return jdbc.sql(SELECT + "WHERE id = :id").param("id", id).query((rs, n) -> map(rs)).optional();
  }

  @Override
  public Optional<ReNormalizationTask> claimPending(UUID id) {
    return jdbc.sql(SELECT + "WHERE id = :id AND status = 'PENDING' FOR UPDATE SKIP LOCKED")
        .param("id", id)
        .query((rs, n) -> map(rs))
        .optional();
  }

  private static ReNormalizationTask map(java.sql.ResultSet rs) throws java.sql.SQLException {
    return ReNormalizationTask.restore(
        rs.getObject("id", UUID.class),
        TaskTargetType.valueOf(rs.getString("target_type")),
        rs.getObject("target_id", UUID.class),
        new TaxonomyVersion(rs.getLong("taxonomy_version")),
        rs.getInt("attempts"));
  }

  @Override
  public void markDone(UUID id, Instant at) {
    jdbc.sql(
            "UPDATE "
                + T
                + "renormalization_task SET status = 'DONE', processed_at = :at WHERE id = :id AND status = 'PENDING'")
        .param("at", Sql.ts(at))
        .param("id", id)
        .update();
  }

  @Override
  public void markFailed(UUID id, String errorCode, Instant at) {
    jdbc.sql(
            "UPDATE "
                + T
                + "renormalization_task SET status = 'FAILED', attempts = attempts + 1,"
                + " last_error = :error, processed_at = :at WHERE id = :id AND status = 'PENDING'")
        .param("error", errorCode)
        .param("at", Sql.ts(at))
        .param("id", id)
        .update();
  }

  @Override
  public void markRetry(UUID id, String errorCode) {
    jdbc.sql(
            "UPDATE "
                + T
                + "renormalization_task SET status = 'PENDING', attempts = attempts + 1,"
                + " last_error = :error WHERE id = :id AND status = 'PENDING'")
        .param("error", errorCode)
        .param("id", id)
        .update();
  }

  @Override
  public int deleteForSeeker(JobSeekerId seeker) {
    return jdbc.sql(
            "DELETE FROM "
                + T
                + "renormalization_task WHERE target_type = 'SEEKER' AND target_id = :s")
        .param("s", seeker.value())
        .update();
  }
}
