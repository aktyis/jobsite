package org.jobsite.cvjobanalysis.infrastructure.persistence;

import static org.jobsite.cvjobanalysis.infrastructure.persistence.Sql.T;

import java.time.Instant;
import java.util.Objects;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.cvjobanalysis.domain.repository.PurgedSeekerRepository;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Tombstones of purged seekers (ID and time only). */
public final class JdbcPurgedSeekerRepository implements PurgedSeekerRepository {

  private final JdbcClient jdbc;

  public JdbcPurgedSeekerRepository(JdbcClient jdbc) {
    this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
  }

  @Override
  public boolean isPurged(JobSeekerId id) {
    return jdbc.sql("SELECT count(*) FROM " + T + "purged_seeker WHERE job_seeker_id = :id")
            .param("id", id.value())
            .query(Long.class)
            .single()
        > 0;
  }

  @Override
  public void markPurged(JobSeekerId id, Instant purgedAt) {
    jdbc.sql(
            "INSERT INTO "
                + T
                + "purged_seeker (job_seeker_id, purged_at) VALUES (:id, :at)"
                + " ON CONFLICT (job_seeker_id) DO NOTHING")
        .param("id", id.value())
        .param("at", Sql.ts(purgedAt))
        .update();
  }
}
