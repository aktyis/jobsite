package org.jobsite.matching.infrastructure.persistence;

import static org.jobsite.matching.infrastructure.persistence.Sql.T;

import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.matching.domain.model.JobMatchingView;
import org.jobsite.matching.domain.repository.JobMatchingViewRepository;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** The job projection. */
public final class JdbcJobMatchingViewRepository implements JobMatchingViewRepository {

  private static final String COLUMNS =
      "job_posting_id, employer_id, profile, profile_version, status_recommendable,"
          + " employer_active, archived, updated_at";

  private final JdbcClient jdbc;
  private final MatchingJson json;

  public JdbcJobMatchingViewRepository(JdbcClient jdbc, MatchingJson json) {
    this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
    this.json = Objects.requireNonNull(json, "json");
  }

  @Override
  public Optional<JobMatchingView> findById(JobPostingId job) {
    lockForUpdateTransaction(job);
    return jdbc.sql(
            "SELECT " + COLUMNS + " FROM " + T + "job_matching_view WHERE job_posting_id = :id")
        .param("id", job.value())
        .query((rs, n) -> map(rs))
        .optional();
  }

  /**
   * Several nodes may handle #22 and #13 of one job at the same time; both read, change and write
   * the whole row. Inside a writing transaction the job is therefore serialised (transaction-scoped
   * advisory lock, namespaced {@code matching:}); it is released at commit. Keep recalculation
   * chunks small (at most 200 seekers): the lock is held for the whole chunk transaction.
   */
  private void lockForUpdateTransaction(JobPostingId job) {
    if (TransactionSynchronizationManager.isActualTransactionActive()
        && !TransactionSynchronizationManager.isCurrentTransactionReadOnly()) {
      lockJob(job);
    }
  }

  private void lockJob(JobPostingId job) {
    jdbc.sql("SELECT pg_advisory_xact_lock(hashtextextended(:key, 0))")
        .param("key", "matching:job:" + job.value())
        .query()
        .singleRow();
  }

  @Override
  public List<JobMatchingView> findByIds(Collection<JobPostingId> jobs) {
    if (jobs.isEmpty()) {
      return List.of();
    }
    return jdbc.sql(
            "SELECT "
                + COLUMNS
                + " FROM "
                + T
                + "job_matching_view WHERE job_posting_id IN (:ids) ORDER BY job_posting_id")
        .param("ids", jobs.stream().map(JobPostingId::value).toList())
        .query((rs, n) -> map(rs))
        .list();
  }

  @Override
  public void save(JobMatchingView v) {
    jdbc.sql(
            "INSERT INTO "
                + T
                + "job_matching_view (job_posting_id, employer_id, profile, profile_version,"
                + " status_recommendable, employer_active, archived, updated_at) VALUES (:id,"
                + " :employer, CAST(:profile AS jsonb), :pv, :rec, :active, :archived, :updated)"
                + " ON CONFLICT (job_posting_id) DO UPDATE SET employer_id = EXCLUDED.employer_id,"
                + " profile = EXCLUDED.profile, profile_version = EXCLUDED.profile_version,"
                + " status_recommendable = EXCLUDED.status_recommendable, employer_active ="
                + " EXCLUDED.employer_active, archived = EXCLUDED.archived, updated_at ="
                + " EXCLUDED.updated_at")
        .param("id", v.jobPostingId().value())
        .param(
            "employer",
            v.employerId() == null ? null : v.employerId().value(),
            java.sql.Types.OTHER)
        .param("profile", v.profile() == null ? null : json.write(v.profile()))
        .param("pv", v.profileVersion())
        .param("rec", v.statusRecommendable())
        .param("active", v.employerActive())
        .param("archived", v.archived())
        .param("updated", Sql.ts(v.updatedAt()))
        .update();
  }

  @Override
  public List<JobMatchingView> findRecommendableWithProfile(JobPostingId after, int limit) {
    return jdbc.sql(
            "SELECT "
                + COLUMNS
                + " FROM "
                + T
                + "job_matching_view WHERE status_recommendable AND employer_active AND profile"
                + " IS NOT NULL AND (CAST(:after AS uuid) IS NULL OR job_posting_id > CAST(:after"
                + " AS uuid)) ORDER BY job_posting_id LIMIT :limit")
        .param("after", after == null ? null : after.value(), java.sql.Types.OTHER)
        .param("limit", limit)
        .query((rs, n) -> map(rs))
        .list();
  }

  @Override
  public List<JobMatchingView> findByEmployer(EmployerId employer) {
    return jdbc.sql(
            "SELECT "
                + COLUMNS
                + " FROM "
                + T
                + "job_matching_view WHERE employer_id = :e ORDER BY job_posting_id")
        .param("e", employer.value())
        .query((rs, n) -> map(rs))
        .list();
  }

  @Override
  public List<JobPostingId> setEmployerActive(EmployerId employer, boolean active) {
    List<UUID> ids =
        jdbc.sql(
                "SELECT job_posting_id FROM "
                    + T
                    + "job_matching_view WHERE employer_id = :e AND employer_active <> :active"
                    + " ORDER BY job_posting_id")
            .param("active", active)
            .param("e", employer.value())
            .query(UUID.class)
            .list();
    if (ids.isEmpty()) {
      return List.of();
    }
    // The same per-job lock as findById, in ascending id order: a #13 or #22 that holds a job
    // finishes first, and one that starts later reads the new flag.
    ids.forEach(id -> lockJob(new JobPostingId(id)));
    return jdbc
        .sql(
            "UPDATE "
                + T
                + "job_matching_view SET employer_active = :active WHERE job_posting_id IN (:ids)"
                + " AND employer_active <> :active RETURNING job_posting_id")
        .param("active", active)
        .param("ids", ids)
        .query(UUID.class)
        .list()
        .stream()
        .map(JobPostingId::new)
        .toList();
  }

  private JobMatchingView map(java.sql.ResultSet rs) throws java.sql.SQLException {
    UUID employer = Sql.uuid(rs, "employer_id");
    String profile = rs.getString("profile");
    return new JobMatchingView(
        new JobPostingId(Sql.uuid(rs, "job_posting_id")),
        employer == null ? null : new EmployerId(employer),
        profile == null ? null : json.readJob(profile),
        rs.getInt("profile_version"),
        rs.getBoolean("status_recommendable"),
        rs.getBoolean("employer_active"),
        rs.getBoolean("archived"),
        Sql.instant(rs, "updated_at"));
  }
}
