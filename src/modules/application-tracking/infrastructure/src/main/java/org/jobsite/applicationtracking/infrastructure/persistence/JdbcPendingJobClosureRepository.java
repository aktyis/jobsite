package org.jobsite.applicationtracking.infrastructure.persistence;

import static org.jobsite.applicationtracking.infrastructure.persistence.Sql.T;

import java.util.List;
import java.util.Objects;
import org.jobsite.applicationtracking.domain.model.ClosureReason;
import org.jobsite.applicationtracking.domain.model.PendingJobClosure;
import org.jobsite.applicationtracking.domain.repository.PendingJobClosureRepository;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Work items of the closure worker; the primary key makes a redelivery an upsert. */
public final class JdbcPendingJobClosureRepository implements PendingJobClosureRepository {

  private final JdbcClient jdbc;

  public JdbcPendingJobClosureRepository(JdbcClient jdbc) {
    this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
  }

  @Override
  public void upsert(PendingJobClosure closure) {
    jdbc.sql(
            "INSERT INTO "
                + T
                + "pending_job_closure (job_posting_id, reason, requested_at)"
                + " VALUES (:job, :reason, :at)"
                + " ON CONFLICT (job_posting_id) DO UPDATE SET reason = EXCLUDED.reason,"
                + " requested_at = EXCLUDED.requested_at")
        .param("job", closure.jobPostingId().value())
        .param("reason", closure.reason().name())
        .param("at", Sql.ts(closure.requestedAt()))
        .update();
  }

  @Override
  public List<PendingJobClosure> findAll() {
    return jdbc.sql(
            "SELECT job_posting_id, reason, requested_at FROM "
                + T
                + "pending_job_closure ORDER BY requested_at, job_posting_id")
        .query((rs, n) ->
            new PendingJobClosure(
                new JobPostingId(Sql.uuid(rs, "job_posting_id")),
                ClosureReason.valueOf(rs.getString("reason")),
                Sql.instant(rs, "requested_at")))
        .list();
  }

  @Override
  public void delete(JobPostingId jobPostingId) {
    jdbc.sql("DELETE FROM " + T + "pending_job_closure WHERE job_posting_id = :job")
        .param("job", jobPostingId.value())
        .update();
  }
}
