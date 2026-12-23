package org.jobsite.applicationtracking.infrastructure.persistence;

import static org.jobsite.applicationtracking.infrastructure.persistence.Sql.T;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.jobsite.applicationtracking.domain.model.Application;
import org.jobsite.applicationtracking.domain.model.ApplicationId;
import org.jobsite.applicationtracking.domain.model.DuplicateApplicationException;
import org.jobsite.applicationtracking.domain.model.StatusChange;
import org.jobsite.applicationtracking.domain.repository.ApplicationRepository;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * JDBC write side of the Application aggregate (P3-JDBC). A new aggregate (version 0) is inserted
 * with stored version 1; a loaded one is updated {@code WHERE id = ? AND version = ?} and a lost
 * race raises {@link OptimisticLockingFailureException}. The history is append-only: missing
 * entries are inserted, and the only UPDATE clears the applicant's user id on purge.
 */
public final class JdbcApplicationRepository implements ApplicationRepository {

  private static final String UNIQUE_VIOLATION = "23505";

  private final JdbcClient jdbc;

  public JdbcApplicationRepository(JdbcClient jdbc) {
    this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
  }

  @Override
  public Optional<Application> findById(ApplicationId id) {
    List<ApplicationRows.Row> rows =
        jdbc.sql("SELECT " + ApplicationRows.COLUMNS + " FROM " + T + "application WHERE id = :id")
            .param("id", id.value())
            .query(ApplicationRows::row)
            .list();
    return ApplicationRows.applications(jdbc, rows).stream().findFirst();
  }

  @Override
  public void save(Application a) {
    if (a.version() == 0L) {
      insert(a);
    } else {
      update(a);
    }
    int stored = a.version() == 0L ? 0 : maxStoredSequence(a.id());
    for (StatusChange c : a.statusHistory()) {
      if (c.sequence() > stored) {
        insertChange(a.id(), c);
      }
    }
    if (a.purged()) {
      jdbc.sql(
              "UPDATE "
                  + T
                  + "application_status_change SET actor_user_account_id = NULL"
                  + " WHERE application_id = :id AND actor_type = 'APPLICANT'"
                  + " AND actor_user_account_id IS NOT NULL")
          .param("id", a.id().value())
          .update();
    }
  }

  @Override
  public void saveAll(Collection<Application> applications) {
    applications.forEach(this::save);
  }

  @Override
  public boolean existsBySeekerAndJob(JobSeekerId seeker, JobPostingId job) {
    return jdbc.sql(
            "SELECT EXISTS (SELECT 1 FROM "
                + T
                + "application WHERE job_seeker_id = :s AND job_posting_id = :j)")
        .param("s", seeker.value())
        .param("j", job.value())
        .query(Boolean.class)
        .single();
  }

  @Override
  public List<Application> findBySeeker(JobSeekerId seeker) {
    List<ApplicationRows.Row> rows =
        jdbc.sql(
                "SELECT "
                    + ApplicationRows.COLUMNS
                    + " FROM "
                    + T
                    + "application WHERE job_seeker_id = :s ORDER BY submitted_at, id")
            .param("s", seeker.value())
            .query(ApplicationRows::row)
            .list();
    return ApplicationRows.applications(jdbc, rows);
  }

  private void insert(Application a) {
    try {
      jdbc.sql(
              "INSERT INTO "
                  + T
                  + "application (id, job_seeker_id, job_posting_id, employer_id, status,"
                  + " submitted_at, last_status_change_at, snapshot_id, resume_document_id,"
                  + " snapshot_captured_at, job_title, job_title_language, employer_name, purged,"
                  + " version) VALUES (:id, :seeker, :job, :employer, :status, :submitted,"
                  + " :lastChange, :snapshot, :resume, :captured, :title, :language, :employerName,"
                  + " :purged, 1)")
          .params(parameters(a))
          .update();
    } catch (DataIntegrityViolationException e) {
      if (isUniqueViolation(e)) {
        throw new DuplicateApplicationException(e);
      }
      throw e;
    }
  }

  /**
   * True when a cause is a PostgreSQL unique violation (SQLState 23505). The only unique keys of
   * the insert are the fresh primary key and {@code uq_application_seeker_job}, so the SQLState
   * identifies the duplicate pair without reading message text.
   */
  static boolean isUniqueViolation(Throwable e) {
    for (Throwable t = e; t != null; t = t.getCause() == t ? null : t.getCause()) {
      if (t instanceof java.sql.SQLException sql && UNIQUE_VIOLATION.equals(sql.getSQLState())) {
        return true;
      }
    }
    return false;
  }

  private void update(Application a) {
    int updated =
        jdbc.sql(
                "UPDATE "
                    + T
                    + "application SET job_seeker_id = :seeker, status = :status,"
                    + " last_status_change_at = :lastChange, snapshot_id = :snapshot,"
                    + " resume_document_id = :resume, snapshot_captured_at = :captured,"
                    + " purged = :purged, version = version + 1"
                    + " WHERE id = :id AND version = :version")
            .params(parameters(a))
            .param("version", a.version())
            .update();
    if (updated == 0) {
      throw new OptimisticLockingFailureException(
          "application " + a.id().value() + " was changed concurrently");
    }
  }

  private int maxStoredSequence(ApplicationId id) {
    return jdbc.sql(
            "SELECT coalesce(max(sequence), 0) FROM "
                + T
                + "application_status_change WHERE application_id = :id")
        .param("id", id.value())
        .query(Integer.class)
        .single();
  }

  private void insertChange(ApplicationId id, StatusChange c) {
    jdbc.sql(
            "INSERT INTO "
                + T
                + "application_status_change (application_id, sequence, from_status, to_status,"
                + " actor_type, actor_user_account_id, closure_reason, at) VALUES (:id, :seq,"
                + " :from, :to, :actorType, :actor, :reason, :at)"
                + " ON CONFLICT (application_id, sequence) DO NOTHING")
        .param("id", id.value())
        .param("seq", c.sequence())
        .param("from", c.from() == null ? null : c.from().name(), java.sql.Types.VARCHAR)
        .param("to", c.to().name())
        .param("actorType", c.actorType().name())
        .param(
            "actor",
            c.actorUserAccountId() == null ? null : c.actorUserAccountId().value(),
            java.sql.Types.OTHER)
        .param(
            "reason",
            c.closureReason() == null ? null : c.closureReason().name(),
            java.sql.Types.VARCHAR)
        .param("at", Sql.ts(c.at()))
        .update();
  }

  private static Map<String, Object> parameters(Application a) {
    Map<String, Object> p = new HashMap<>();
    p.put("id", a.id().value());
    p.put("seeker", a.jobSeekerId() == null ? null : a.jobSeekerId().value());
    p.put("job", a.jobPostingId().value());
    p.put("employer", a.employerId().value());
    p.put("status", a.status().name());
    p.put("submitted", Sql.ts(a.submittedAt()));
    p.put("lastChange", Sql.ts(a.lastStatusChangeAt()));
    p.put("snapshot", a.submittedProfile().snapshotId());
    p.put(
        "resume",
        a.submittedProfile().resumeDocumentId() == null
            ? null
            : a.submittedProfile().resumeDocumentId().value());
    p.put("captured", Sql.ts(a.submittedProfile().capturedAt()));
    p.put("title", a.jobSummary().title());
    p.put("language", a.jobSummary().titleLanguage().name());
    p.put("employerName", a.jobSummary().employerName());
    p.put("purged", a.purged());
    return p;
  }
}
