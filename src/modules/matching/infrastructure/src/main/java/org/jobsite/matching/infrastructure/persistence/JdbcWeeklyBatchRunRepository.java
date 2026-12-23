package org.jobsite.matching.infrastructure.persistence;

import static org.jobsite.matching.infrastructure.persistence.Sql.T;

import java.time.LocalDate;
import java.util.Objects;
import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.matching.domain.model.WeeklyBatchRun;
import org.jobsite.matching.domain.repository.WeeklyBatchRunRepository;
import org.springframework.jdbc.core.simple.JdbcClient;

/** The progress of the weekly batch, one row per ISO week. */
public final class JdbcWeeklyBatchRunRepository implements WeeklyBatchRunRepository {

  private final JdbcClient jdbc;

  public JdbcWeeklyBatchRunRepository(JdbcClient jdbc) {
    this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
  }

  @Override
  public Optional<WeeklyBatchRun> find(LocalDate week) {
    return jdbc.sql(
            "SELECT batch_week, started_at, last_seeker_id, completed_at FROM "
                + T
                + "weekly_batch_run WHERE batch_week = :week")
        .param("week", week)
        .query((rs, n) -> {
          java.util.UUID last = Sql.uuid(rs, "last_seeker_id");
          return new WeeklyBatchRun(
              Sql.date(rs, "batch_week"),
              Sql.instant(rs, "started_at"),
              last == null ? null : new JobSeekerId(last),
              Sql.instant(rs, "completed_at"));
        })
        .optional();
  }

  @Override
  public void save(WeeklyBatchRun run) {
    jdbc.sql(
            "INSERT INTO "
                + T
                + "weekly_batch_run (batch_week, started_at, last_seeker_id, completed_at)"
                + " VALUES (:week, :started, :last, :completed)"
                + " ON CONFLICT (batch_week) DO UPDATE SET last_seeker_id ="
                + " GREATEST(weekly_batch_run.last_seeker_id, EXCLUDED.last_seeker_id),"
                + " completed_at = COALESCE(weekly_batch_run.completed_at, EXCLUDED.completed_at)")
        .param("week", run.batchWeek())
        .param("started", Sql.ts(run.startedAt()))
        .param("last", run.lastSeekerId() == null ? null : run.lastSeekerId().value())
        .param("completed", Sql.ts(run.completedAt()))
        .update();
  }

  @Override
  public boolean tryClaim(
      LocalDate week, String owner, java.time.Instant now, java.time.Instant until) {
    return jdbc.sql(
                "INSERT INTO "
                    + T
                    + "weekly_batch_run AS w (batch_week, started_at, claimed_by, claimed_until)"
                    + " VALUES (:week, :now, :owner, :until)"
                    + " ON CONFLICT (batch_week) DO UPDATE SET claimed_by = :owner, claimed_until"
                    + " = :until WHERE w.completed_at IS NULL AND (w.claimed_by = :owner OR"
                    + " w.claimed_until IS NULL OR w.claimed_until < :now)")
            .param("week", week)
            .param("now", Sql.ts(now))
            .param("owner", owner)
            .param("until", Sql.ts(until))
            .update()
        > 0;
  }
}
