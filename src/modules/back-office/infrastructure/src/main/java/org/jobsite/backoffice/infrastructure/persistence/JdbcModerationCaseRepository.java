package org.jobsite.backoffice.infrastructure.persistence;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.jobsite.backoffice.domain.model.ActionOutcome;
import org.jobsite.backoffice.domain.model.AdminAuditEntryId;
import org.jobsite.backoffice.domain.model.ModerationCase;
import org.jobsite.backoffice.domain.model.ModerationCaseId;
import org.jobsite.backoffice.domain.model.ModerationDecision;
import org.jobsite.backoffice.domain.model.ModerationReasonCode;
import org.jobsite.backoffice.domain.repository.ModerationCaseRepository;
import org.jobsite.buildingblocks.sharedkernel.AdminId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Moderation cases; optimistic locking on {@code version}. */
public final class JdbcModerationCaseRepository implements ModerationCaseRepository {

  private static final String COLUMNS =
      "id, job_posting_id, decision, reason_code, reason, moderator_id, decided_at, outcome,"
          + " owner_error_code, audit_entry_id, suspend_audit_entry_id, version";

  private static final RowMapper<ModerationCase> MAPPER =
      (rs, n) -> {
        String code = rs.getString("reason_code");
        UUID suspend = Sql.uuid(rs, "suspend_audit_entry_id");
        return ModerationCase.rehydrate(
            new ModerationCaseId(Sql.uuid(rs, "id")),
            new JobPostingId(Sql.uuid(rs, "job_posting_id")),
            ModerationDecision.valueOf(rs.getString("decision")),
            code == null ? null : ModerationReasonCode.valueOf(code),
            rs.getString("reason"),
            new AdminId(Sql.uuid(rs, "moderator_id")),
            Sql.instant(rs, "decided_at"),
            ActionOutcome.valueOf(rs.getString("outcome")),
            rs.getString("owner_error_code"),
            new AdminAuditEntryId(Sql.uuid(rs, "audit_entry_id")),
            suspend == null ? null : new AdminAuditEntryId(suspend),
            rs.getLong("version"));
      };

  private final JdbcClient jdbc;

  public JdbcModerationCaseRepository(JdbcClient jdbc) {
    this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
  }

  @Override
  public void save(ModerationCase c) {
    int updated =
        jdbc.sql(
                "UPDATE "
                    + Sql.T
                    + "moderation_case SET outcome = :outcome, owner_error_code = :code,"
                    + " audit_entry_id = :audit, suspend_audit_entry_id = :suspend,"
                    + " version = version + 1 WHERE id = :id AND version = :version")
            .param("outcome", c.outcome().name())
            .param("code", c.ownerErrorCode())
            .param("audit", c.auditEntryId().value())
            .param(
                "suspend", c.suspendAuditEntryId() == null ? null : c.suspendAuditEntryId().value())
            .param("id", c.id().value())
            .param("version", c.version())
            .update();
    if (updated == 1) {
      return;
    }
    boolean exists =
        jdbc.sql("SELECT count(*) FROM " + Sql.T + "moderation_case WHERE id = :id")
                .param("id", c.id().value())
                .query(Long.class)
                .single()
            > 0;
    if (exists) {
      throw new OptimisticLockingFailureException("moderation case changed concurrently");
    }
    jdbc.sql(
            "INSERT INTO "
                + Sql.T
                + "moderation_case ("
                + COLUMNS
                + ") VALUES (:id, :job, :decision, :reasonCode, :reason, :moderator, :decidedAt,"
                + " :outcome, :code, :audit, :suspend, 0)")
        .param("id", c.id().value())
        .param("job", c.jobPostingId().value())
        .param("decision", c.decision().name())
        .param("reasonCode", c.reasonCode() == null ? null : c.reasonCode().name())
        .param("reason", c.reason())
        .param("moderator", c.moderatorId().value())
        .param("decidedAt", Sql.ts(c.decidedAt()))
        .param("outcome", c.outcome().name())
        .param("code", c.ownerErrorCode())
        .param("audit", c.auditEntryId().value())
        .param("suspend", c.suspendAuditEntryId() == null ? null : c.suspendAuditEntryId().value())
        .update();
  }

  @Override
  public Optional<ModerationCase> findById(ModerationCaseId id) {
    return jdbc.sql("SELECT " + COLUMNS + " FROM " + Sql.T + "moderation_case WHERE id = :id")
        .param("id", id.value())
        .query(MAPPER)
        .optional();
  }

  @Override
  public List<ModerationCase> findByJobPosting(JobPostingId jobPostingId) {
    return jdbc.sql(
            "SELECT "
                + COLUMNS
                + " FROM "
                + Sql.T
                + "moderation_case WHERE job_posting_id = :job ORDER BY decided_at DESC, id")
        .param("job", jobPostingId.value())
        .query(MAPPER)
        .list();
  }
}
