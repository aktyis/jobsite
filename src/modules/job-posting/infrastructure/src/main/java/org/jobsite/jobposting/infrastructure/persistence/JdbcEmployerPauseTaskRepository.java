package org.jobsite.jobposting.infrastructure.persistence;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.jobposting.domain.repository.EmployerPauseTaskRepository;
import org.springframework.jdbc.core.simple.JdbcClient;

/** {@code employer_pause_task} (SAGA-DC-1): claimed with FOR UPDATE SKIP LOCKED. */
public final class JdbcEmployerPauseTaskRepository implements EmployerPauseTaskRepository {

  private final JdbcClient jdbc;

  public JdbcEmployerPauseTaskRepository(JdbcClient jdbc) {
    this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
  }

  @Override
  public boolean addIfAbsent(EmployerId employerId, JobPostingId jobPostingId, Instant createdAt) {
    return jdbc.sql(
                "INSERT INTO job_posting.employer_pause_task (employer_id, job_posting_id, status, attempts,"
                    + " created_at) VALUES (:e, :p, 'PENDING', 0, :at)"
                    + " ON CONFLICT (employer_id, job_posting_id) DO UPDATE SET status = 'PENDING',"
                    + " attempts = 0, created_at = EXCLUDED.created_at, done_at = NULL"
                    + " WHERE job_posting.employer_pause_task.status = 'DONE'")
            .param("e", employerId.value())
            .param("p", jobPostingId.value())
            .param("at", Timestamp.from(createdAt))
            .update()
        > 0;
  }

  @Override
  public List<JobPostingId> findPending(int limit) {
    return jdbc
        .sql(
            "SELECT job_posting_id FROM job_posting.employer_pause_task WHERE status = 'PENDING'"
                + " ORDER BY attempts, created_at, job_posting_id LIMIT :limit")
        .param("limit", limit)
        .query(UUID.class)
        .list()
        .stream()
        .map(JobPostingId::new)
        .toList();
  }

  @Override
  public boolean lockPending(JobPostingId jobPostingId) {
    return !jdbc.sql(
            "SELECT 1 FROM job_posting.employer_pause_task WHERE job_posting_id = :p AND status = 'PENDING'"
                + " FOR UPDATE SKIP LOCKED")
        .param("p", jobPostingId.value())
        .query(Integer.class)
        .list()
        .isEmpty();
  }

  @Override
  public void markDone(JobPostingId jobPostingId, Instant doneAt) {
    jdbc.sql(
            "UPDATE job_posting.employer_pause_task SET status = 'DONE', done_at = :at"
                + " WHERE job_posting_id = :p")
        .param("at", Timestamp.from(doneAt))
        .param("p", jobPostingId.value())
        .update();
  }

  @Override
  public int recordFailure(JobPostingId jobPostingId) {
    return jdbc.sql(
            "UPDATE job_posting.employer_pause_task SET attempts = attempts + 1 WHERE job_posting_id = :p"
                + " RETURNING attempts")
        .param("p", jobPostingId.value())
        .query(Integer.class)
        .optional()
        .orElse(0);
  }
}
