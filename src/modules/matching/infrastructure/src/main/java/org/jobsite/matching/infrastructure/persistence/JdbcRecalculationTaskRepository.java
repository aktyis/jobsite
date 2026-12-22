package org.jobsite.matching.infrastructure.persistence;

import static org.jobsite.matching.infrastructure.persistence.Sql.T;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.jobsite.matching.domain.model.RecalculationTask;
import org.jobsite.matching.domain.model.TaskStatus;
import org.jobsite.matching.domain.model.TaskType;
import org.jobsite.matching.domain.repository.RecalculationTaskRepository;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * The recalculation queue. A claim is one atomic statement ({@code FOR UPDATE SKIP LOCKED}), so
 * several nodes never run the same task; a claim of a crashed node expires with its lease.
 * Completion statements carry a status guard, so a task that was reclaimed after its lease expired
 * is never completed twice.
 */
public final class JdbcRecalculationTaskRepository implements RecalculationTaskRepository {

  private static final String ZERO_UUID = "00000000-0000-0000-0000-000000000000";

  private static final String COLUMNS =
      "id, task_type, target_id, status, attempts, available_at, created_at, last_error,"
          + " claimed_until";

  private final JdbcClient jdbc;

  public JdbcRecalculationTaskRepository(JdbcClient jdbc) {
    this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
  }

  /**
   * A new task is due at once: its {@code available_at} is never later than the database clock, so
   * a node whose clock runs ahead cannot create a task that the other nodes may not claim yet.
   */
  @Override
  public boolean enqueue(TaskType type, UUID target, Instant now) {
    return jdbc.sql(
                "INSERT INTO "
                    + T
                    + "recalculation_task (task_type, target_id, status, attempts, available_at,"
                    + " created_at) VALUES (:type, :target, 'PENDING', 0, LEAST(CAST(:now AS timestamptz),"
                    + " now()), :now)"
                    + " ON CONFLICT (task_type, coalesce(target_id, '"
                    + ZERO_UUID
                    + "')) WHERE status = 'PENDING' DO NOTHING")
            .param("type", type.name())
            .param("target", target)
            .param("now", Sql.ts(now))
            .update()
        > 0;
  }

  @Override
  public Optional<RecalculationTask> claimNext(Instant now, Duration lease) {
    return jdbc.sql(
            "UPDATE "
                + T
                + "recalculation_task SET status = 'RUNNING', claimed_until = :until WHERE id ="
                + " (SELECT id FROM "
                + T
                + "recalculation_task WHERE (status = 'PENDING' AND available_at <= :now) OR"
                + " (status = 'RUNNING' AND claimed_until < :now) ORDER BY id FOR UPDATE SKIP"
                + " LOCKED LIMIT 1) RETURNING "
                + COLUMNS)
        .param("until", Sql.ts(now.plus(lease)))
        .param("now", Sql.ts(now))
        .query((rs, n) ->
            new RecalculationTask(
                rs.getLong("id"),
                TaskType.valueOf(rs.getString("task_type")),
                Sql.uuid(rs, "target_id"),
                TaskStatus.valueOf(rs.getString("status")),
                rs.getInt("attempts"),
                Sql.instant(rs, "available_at"),
                Sql.instant(rs, "created_at"),
                rs.getString("last_error"),
                Sql.instant(rs, "claimed_until")))
        .optional();
  }

  @Override
  public void markDone(long id) {
    jdbc.sql(
            "UPDATE "
                + T
                + "recalculation_task SET status = 'DONE', claimed_until = NULL WHERE id = :id"
                + " AND status = 'RUNNING'")
        .param("id", id)
        .update();
  }

  @Override
  public void markRetry(long id, String errorCode, Instant availableAt) {
    // A newer PENDING task of the same target already covers this work: finish this one instead.
    jdbc.sql(
            "UPDATE "
                + T
                + "recalculation_task t SET attempts = t.attempts + 1, last_error = :error,"
                + " claimed_until = NULL, available_at = :at, status = CASE WHEN EXISTS (SELECT 1"
                + " FROM "
                + T
                + "recalculation_task p WHERE p.status = 'PENDING' AND p.task_type = t.task_type"
                + " AND coalesce(p.target_id, '"
                + ZERO_UUID
                + "') = coalesce(t.target_id, '"
                + ZERO_UUID
                + "')) THEN 'DONE' ELSE 'PENDING' END WHERE t.id = :id AND t.status = 'RUNNING'")
        .param("error", errorCode)
        .param("at", Sql.ts(availableAt))
        .param("id", id)
        .update();
  }

  @Override
  public void markFailed(long id, String errorCode) {
    jdbc.sql(
            "UPDATE "
                + T
                + "recalculation_task SET status = 'FAILED', attempts = attempts + 1, last_error ="
                + " :error, claimed_until = NULL WHERE id = :id AND status = 'RUNNING'")
        .param("error", errorCode)
        .param("id", id)
        .update();
  }

  @Override
  public int deleteForTarget(UUID target) {
    return jdbc.sql("DELETE FROM " + T + "recalculation_task WHERE target_id = :target")
        .param("target", target)
        .update();
  }
}
