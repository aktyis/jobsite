package org.jobsite.applicationtracking.infrastructure.persistence;

import static org.jobsite.applicationtracking.infrastructure.persistence.Sql.T;

import java.util.Objects;
import java.util.Optional;
import org.jobsite.applicationtracking.domain.model.ApplicantVisibility;
import org.jobsite.applicationtracking.domain.repository.ApplicantVisibilityRepository;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.springframework.jdbc.core.simple.JdbcClient;

/** One state row per seeker (INV-BC13-16); no application row is touched. */
public final class JdbcApplicantVisibilityRepository implements ApplicantVisibilityRepository {

  private final JdbcClient jdbc;

  public JdbcApplicantVisibilityRepository(JdbcClient jdbc) {
    this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
  }

  @Override
  public Optional<ApplicantVisibility> find(JobSeekerId seeker) {
    return jdbc.sql(
            "SELECT job_seeker_id, hidden, changed_at FROM "
                + T
                + "applicant_visibility WHERE job_seeker_id = :id")
        .param("id", seeker.value())
        .query((rs, n) ->
            new ApplicantVisibility(
                new JobSeekerId(Sql.uuid(rs, "job_seeker_id")),
                rs.getBoolean("hidden"),
                Sql.instant(rs, "changed_at")))
        .optional();
  }

  @Override
  public void save(ApplicantVisibility visibility) {
    jdbc.sql(
            "INSERT INTO "
                + T
                + "applicant_visibility (job_seeker_id, hidden, changed_at)"
                + " VALUES (:id, :hidden, :at)"
                + " ON CONFLICT (job_seeker_id) DO UPDATE SET hidden = EXCLUDED.hidden,"
                + " changed_at = EXCLUDED.changed_at"
                + " WHERE applicant_visibility.changed_at < EXCLUDED.changed_at")
        .param("id", visibility.jobSeekerId().value())
        .param("hidden", visibility.hidden())
        .param("at", Sql.ts(visibility.changedAt()))
        .update();
  }

  @Override
  public void delete(JobSeekerId seeker) {
    jdbc.sql("DELETE FROM " + T + "applicant_visibility WHERE job_seeker_id = :id")
        .param("id", seeker.value())
        .update();
  }
}
