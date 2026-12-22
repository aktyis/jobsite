package org.jobsite.activitytracking.infrastructure.persistence;

import java.sql.Timestamp;
import java.util.Objects;
import org.jobsite.activitytracking.domain.model.PurgedSeeker;
import org.jobsite.activitytracking.domain.repository.PurgedSeekerRepository;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.springframework.jdbc.core.simple.JdbcClient;

/** {@link PurgedSeekerRepository} on plain JDBC, with the per-seeker advisory lock (Q-BC10-P08). */
public final class JdbcPurgedSeekerRepository implements PurgedSeekerRepository {

  private final JdbcClient jdbc;

  public JdbcPurgedSeekerRepository(JdbcClient jdbc) {
    this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
  }

  @Override
  public boolean exists(JobSeekerId id) {
    return jdbc.sql(
            "SELECT EXISTS (SELECT 1 FROM activity_tracking.purged_seeker WHERE job_seeker_id ="
                + " :id)")
        .param("id", id.value())
        .query(Boolean.class)
        .single();
  }

  @Override
  public void upsert(PurgedSeeker seeker) {
    jdbc.sql(
            "INSERT INTO activity_tracking.purged_seeker (job_seeker_id, purged_at) VALUES (:id,"
                + " :at) ON CONFLICT (job_seeker_id) DO NOTHING")
        .param("id", seeker.jobSeekerId().value())
        .param("at", Timestamp.from(seeker.purgedAt()))
        .update();
  }

  @Override
  public void lockSeeker(JobSeekerId id) {
    jdbc.sql("SELECT pg_advisory_xact_lock(hashtextextended(:s, 0))")
        .param("s", id.value().toString())
        .query()
        .listOfRows();
  }
}
