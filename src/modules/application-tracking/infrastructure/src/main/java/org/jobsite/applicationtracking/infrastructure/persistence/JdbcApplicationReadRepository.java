package org.jobsite.applicationtracking.infrastructure.persistence;

import static org.jobsite.applicationtracking.infrastructure.persistence.Sql.T;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jobsite.applicationtracking.domain.model.Application;
import org.jobsite.applicationtracking.domain.model.ApplicationId;
import org.jobsite.applicationtracking.domain.model.ApplicationStatus;
import org.jobsite.applicationtracking.domain.repository.ApplicationReadRepository;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Read side on plain SQL, newest first. The employer list reads {@code ix_application_employer}
 * (partial on {@code purged = false}) and excludes hidden applicants with a {@code NOT EXISTS} on
 * {@code applicant_visibility} ({@code ix_applicant_hidden}).
 */
public final class JdbcApplicationReadRepository implements ApplicationReadRepository {

  private static final String NEWEST_FIRST = " ORDER BY submitted_at DESC, id DESC";

  private static final String EMPLOYER_VISIBLE =
      " FROM "
          + T
          + "application a WHERE a.employer_id = :employer AND a.purged = false"
          + " AND NOT EXISTS (SELECT 1 FROM "
          + T
          + "applicant_visibility v WHERE v.job_seeker_id = a.job_seeker_id AND v.hidden)";

  private final JdbcClient jdbc;

  public JdbcApplicationReadRepository(JdbcClient jdbc) {
    this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
  }

  @Override
  public List<Application> pageOfSeeker(JobSeekerId seeker, int offset, int limit) {
    List<ApplicationRows.Row> rows =
        jdbc.sql(
                "SELECT "
                    + ApplicationRows.COLUMNS
                    + " FROM "
                    + T
                    + "application WHERE job_seeker_id = :s"
                    + NEWEST_FIRST
                    + " LIMIT :limit OFFSET :offset")
            .param("s", seeker.value())
            .param("limit", limit)
            .param("offset", offset)
            .query(ApplicationRows::row)
            .list();
    return ApplicationRows.applications(jdbc, rows);
  }

  @Override
  public long countOfSeeker(JobSeekerId seeker) {
    return jdbc.sql("SELECT count(*) FROM " + T + "application WHERE job_seeker_id = :s")
        .param("s", seeker.value())
        .query(Long.class)
        .single();
  }

  @Override
  public List<Application> pageForEmployer(
      EmployerId employer, JobPostingId job, ApplicationStatus status, int offset, int limit) {
    Map<String, Object> params = filterParams(employer, job, status);
    params.put("limit", limit);
    params.put("offset", offset);
    List<ApplicationRows.Row> rows =
        jdbc.sql(
                "SELECT "
                    + prefixed(ApplicationRows.COLUMNS)
                    + EMPLOYER_VISIBLE
                    + filters(job, status)
                    + " ORDER BY a.submitted_at DESC, a.id DESC LIMIT :limit OFFSET :offset")
            .params(params)
            .query(ApplicationRows::row)
            .list();
    return ApplicationRows.applications(jdbc, rows);
  }

  @Override
  public long countForEmployer(EmployerId employer, JobPostingId job, ApplicationStatus status) {
    return jdbc.sql("SELECT count(*)" + EMPLOYER_VISIBLE + filters(job, status))
        .params(filterParams(employer, job, status))
        .query(Long.class)
        .single();
  }

  @Override
  public List<ApplicationId> findOpenIdsByJob(JobPostingId job, int limit) {
    return jdbc.sql(
            "SELECT id FROM "
                + T
                + "application WHERE job_posting_id = :job AND status IN ('SUBMITTED', 'VIEWED')"
                + " ORDER BY submitted_at, id LIMIT :limit")
        .param("job", job.value())
        .param("limit", limit)
        .query((rs, n) -> new ApplicationId(Sql.uuid(rs, "id")))
        .list();
  }

  private static String filters(JobPostingId job, ApplicationStatus status) {
    return (job == null ? "" : " AND a.job_posting_id = :job")
        + (status == null ? "" : " AND a.status = :status");
  }

  private static Map<String, Object> filterParams(
      EmployerId employer, JobPostingId job, ApplicationStatus status) {
    Map<String, Object> params = new HashMap<>();
    params.put("employer", employer.value());
    if (job != null) {
      params.put("job", job.value());
    }
    if (status != null) {
      params.put("status", status.name());
    }
    return params;
  }

  /** The column list with the alias {@code a.}. */
  private static String prefixed(String columns) {
    return "a." + columns.replace(", ", ", a.");
  }
}
