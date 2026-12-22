package org.jobsite.matching.infrastructure.persistence;

import static org.jobsite.matching.infrastructure.persistence.Sql.T;

import java.time.Instant;
import java.util.Objects;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.matching.domain.repository.PurgedSeekerRepository;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Tombstones of purged seekers (ID and time only, INV-BC11-36). */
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
  public java.util.Set<JobSeekerId> purgedAmong(java.util.Collection<JobSeekerId> seekers) {
    if (seekers.isEmpty()) {
      return java.util.Set.of();
    }
    return jdbc
        .sql("SELECT job_seeker_id FROM " + T + "purged_seeker WHERE job_seeker_id IN (:ids)")
        .param("ids", seekers.stream().map(JobSeekerId::value).toList())
        .query(java.util.UUID.class)
        .list()
        .stream()
        .map(JobSeekerId::new)
        .collect(java.util.stream.Collectors.toSet());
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
