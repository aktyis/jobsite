package org.jobsite.jobdiscovery.infrastructure.persistence;

import static org.jobsite.jobdiscovery.infrastructure.persistence.Sql.T;

import java.time.Instant;
import java.util.Objects;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.jobdiscovery.domain.model.SavedSearchId;
import org.jobsite.jobdiscovery.domain.repository.SavedSearchMatchRepository;
import org.springframework.jdbc.core.simple.JdbcClient;

/** The alerted (saved search, job) pairs; the primary key is the idempotency key (INV-BC12-10). */
public final class JdbcSavedSearchMatchRepository implements SavedSearchMatchRepository {

  private final JdbcClient jdbc;

  public JdbcSavedSearchMatchRepository(JdbcClient jdbc) {
    this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
  }

  @Override
  public boolean insertIfAbsent(
      SavedSearchId search, JobPostingId job, JobSeekerId seeker, Instant matchedAt) {
    return jdbc.sql(
                "INSERT INTO "
                    + T
                    + "saved_search_match (saved_search_id, job_posting_id, job_seeker_id,"
                    + " matched_at) VALUES (:s, :j, :u, :at)"
                    + " ON CONFLICT (saved_search_id, job_posting_id) DO NOTHING")
            .param("s", search.value())
            .param("j", job.value())
            .param("u", seeker.value())
            .param("at", Sql.ts(matchedAt))
            .update()
        == 1;
  }

  @Override
  public int deleteBySeeker(JobSeekerId seeker) {
    return jdbc.sql("DELETE FROM " + T + "saved_search_match WHERE job_seeker_id = :id")
        .param("id", seeker.value())
        .update();
  }
}
