package org.jobsite.applicationtracking.infrastructure.persistence;

import static org.jobsite.applicationtracking.infrastructure.persistence.Sql.T;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.jobsite.applicationtracking.domain.model.Application;
import org.jobsite.applicationtracking.domain.model.ApplicationId;
import org.jobsite.applicationtracking.domain.model.ApplicationStatus;
import org.jobsite.applicationtracking.domain.model.ClosureReason;
import org.jobsite.applicationtracking.domain.model.JobSummary;
import org.jobsite.applicationtracking.domain.model.ProfileSnapshotRef;
import org.jobsite.applicationtracking.domain.model.StatusActorType;
import org.jobsite.applicationtracking.domain.model.StatusChange;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Row mapping of the application tables, shared by the write and the read repository. */
final class ApplicationRows {

  /** The columns of {@code application} that {@link #application} reads. */
  static final String COLUMNS =
      "id, job_seeker_id, job_posting_id, employer_id, status, submitted_at,"
          + " last_status_change_at, snapshot_id, resume_document_id, snapshot_captured_at,"
          + " job_title, job_title_language, employer_name, purged, version";

  private ApplicationRows() {}

  /** One application row without its history (see {@link #loadHistories}). */
  record Row(
      UUID id,
      UUID jobSeekerId,
      UUID jobPostingId,
      UUID employerId,
      String status,
      java.time.Instant submittedAt,
      java.time.Instant lastStatusChangeAt,
      UUID snapshotId,
      UUID resumeDocumentId,
      java.time.Instant snapshotCapturedAt,
      String jobTitle,
      String jobTitleLanguage,
      String employerName,
      boolean purged,
      long version) {}

  static Row row(ResultSet rs, int rowNum) throws SQLException {
    return new Row(
        Sql.uuid(rs, "id"),
        Sql.uuid(rs, "job_seeker_id"),
        Sql.uuid(rs, "job_posting_id"),
        Sql.uuid(rs, "employer_id"),
        rs.getString("status"),
        Sql.instant(rs, "submitted_at"),
        Sql.instant(rs, "last_status_change_at"),
        Sql.uuid(rs, "snapshot_id"),
        Sql.uuid(rs, "resume_document_id"),
        Sql.instant(rs, "snapshot_captured_at"),
        rs.getString("job_title"),
        rs.getString("job_title_language"),
        rs.getString("employer_name"),
        rs.getBoolean("purged"),
        rs.getLong("version"));
  }

  static StatusChange change(ResultSet rs, int rowNum) throws SQLException {
    String from = rs.getString("from_status");
    UUID actor = Sql.uuid(rs, "actor_user_account_id");
    String reason = rs.getString("closure_reason");
    return new StatusChange(
        rs.getInt("sequence"),
        from == null ? null : ApplicationStatus.valueOf(from),
        ApplicationStatus.valueOf(rs.getString("to_status")),
        StatusActorType.valueOf(rs.getString("actor_type")),
        actor == null ? null : new UserAccountId(actor),
        reason == null ? null : ClosureReason.valueOf(reason),
        Sql.instant(rs, "at"));
  }

  static Application application(Row r, List<StatusChange> history) {
    UUID seeker = r.jobSeekerId();
    UUID resume = r.resumeDocumentId();
    return Application.rehydrate(
        new ApplicationId(r.id()),
        r.version(),
        seeker == null ? null : new JobSeekerId(seeker),
        new JobPostingId(r.jobPostingId()),
        new EmployerId(r.employerId()),
        new ProfileSnapshotRef(
            r.snapshotId(), resume == null ? null : new DocumentId(resume), r.snapshotCapturedAt()),
        new JobSummary(
            r.jobTitle(),
            Language.valueOf(r.jobTitleLanguage().toUpperCase(Locale.ROOT)),
            r.employerName()),
        ApplicationStatus.valueOf(r.status()),
        r.submittedAt(),
        r.lastStatusChangeAt(),
        history,
        r.purged());
  }

  /** The histories of the given applications in one statement, in sequence order. */
  static Map<UUID, List<StatusChange>> loadHistories(JdbcClient jdbc, Collection<UUID> ids) {
    Map<UUID, List<StatusChange>> byApplication = new HashMap<>();
    if (ids.isEmpty()) {
      return byApplication;
    }
    jdbc.sql(
            "SELECT application_id, sequence, from_status, to_status, actor_type,"
                + " actor_user_account_id, closure_reason, at FROM "
                + T
                + "application_status_change WHERE application_id IN (:ids)"
                + " ORDER BY application_id, sequence")
        .param("ids", List.copyOf(ids))
        .query((rs, n) -> {
          byApplication
              .computeIfAbsent(Sql.uuid(rs, "application_id"), k -> new ArrayList<>())
              .add(change(rs, n));
          return null;
        })
        .list();
    return byApplication;
  }

  /** Rehydrates the rows with their histories. */
  static List<Application> applications(JdbcClient jdbc, List<Row> rows) {
    Map<UUID, List<StatusChange>> histories =
        loadHistories(jdbc, rows.stream().map(Row::id).toList());
    return rows.stream()
        .map(r -> application(r, histories.getOrDefault(r.id(), List.of())))
        .toList();
  }
}
