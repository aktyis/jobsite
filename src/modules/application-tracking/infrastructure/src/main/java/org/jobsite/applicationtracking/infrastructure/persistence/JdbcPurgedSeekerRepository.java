package org.jobsite.applicationtracking.infrastructure.persistence;

import static org.jobsite.applicationtracking.infrastructure.persistence.Sql.T;

import java.time.Instant;
import java.util.Objects;
import org.jobsite.applicationtracking.domain.repository.PurgedSeekerRepository;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Tombstones of purged seekers (ID and time only, INV-BC13-17). */
public final class JdbcPurgedSeekerRepository implements PurgedSeekerRepository {

  private final JdbcClient jdbc;

  public JdbcPurgedSeekerRepository(JdbcClient jdbc) {
    this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
  }

  @Override
  public boolean isPurged(JobSeekerId seeker) {
    return jdbc.sql(
            "SELECT EXISTS (SELECT 1 FROM " + T + "purged_seeker WHERE job_seeker_id = :id)")
        .param("id", seeker.value())
        .query(Boolean.class)
        .single();
  }

  @Override
  public void markPurged(JobSeekerId seeker, Instant purgedAt) {
    jdbc.sql(
            "INSERT INTO "
                + T
                + "purged_seeker (job_seeker_id, purged_at) VALUES (:id, :at)"
                + " ON CONFLICT (job_seeker_id) DO NOTHING")
        .param("id", seeker.value())
        .param("at", Sql.ts(purgedAt))
        .update();
  }
}
