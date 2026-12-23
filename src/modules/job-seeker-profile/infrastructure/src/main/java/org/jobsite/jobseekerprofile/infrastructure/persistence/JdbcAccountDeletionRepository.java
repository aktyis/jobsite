package org.jobsite.jobseekerprofile.infrastructure.persistence;

import static org.jobsite.jobseekerprofile.infrastructure.persistence.Sql.instant;
import static org.jobsite.jobseekerprofile.infrastructure.persistence.Sql.ts;
import static org.jobsite.jobseekerprofile.infrastructure.persistence.Sql.uuid;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.jobseekerprofile.domain.model.deletion.AccountDeletion;
import org.jobsite.jobseekerprofile.domain.model.deletion.AccountDeletionRef;
import org.jobsite.jobseekerprofile.domain.model.deletion.AccountDeletionState;
import org.jobsite.jobseekerprofile.domain.model.deletion.DeletionContext;
import org.jobsite.jobseekerprofile.domain.model.deletion.PurgeAck;
import org.jobsite.jobseekerprofile.domain.repository.AccountDeletionRepository;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * {@link AccountDeletionRepository} on {@code account_deletion} / {@code account_deletion_ack}.
 * {@link #findByIdForUpdate} takes the row lock, which serialises acks of different modules on
 * different instances (P3-BC04-T-ACKRACE); the version column guards every update as well.
 */
public final class JdbcAccountDeletionRepository implements AccountDeletionRepository {

  private static final String T = "job_seeker_profile.";

  private final JdbcClient jdbc;

  public JdbcAccountDeletionRepository(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public Optional<AccountDeletion> findById(JobSeekerId jobSeekerId) {
    return load("", jobSeekerId);
  }

  @Override
  public Optional<AccountDeletion> findByIdForUpdate(JobSeekerId jobSeekerId) {
    return load(" FOR UPDATE", jobSeekerId);
  }

  private Optional<AccountDeletion> load(String lock, JobSeekerId id) {
    return jdbc.sql("SELECT * FROM " + T + "account_deletion WHERE job_seeker_id = :id" + lock)
        .param("id", id.value())
        .query(this::row)
        .optional();
  }

  @Override
  public void save(AccountDeletion d) {
    if (d.version() == 0) {
      jdbc.sql(
              "INSERT INTO "
                  + T
                  + "account_deletion (job_seeker_id, state, requested_at, deadline_at,"
                  + " retry_count, last_retry_at, completed_at, escalated_at, origin_event_id,"
                  + " origin_correlation_id, version) VALUES (:id, :state, :requested, :deadline,"
                  + " :retries, :lastRetry, :completed, :escalated, :originEvent,"
                  + " :originCorrelation, 1)"
                  + " ON CONFLICT (job_seeker_id) DO NOTHING")
          .param("id", d.jobSeekerId().value())
          .param("state", d.state().name())
          .param("requested", ts(d.requestedAt()))
          .param("deadline", ts(d.deadlineAt()))
          .param("retries", d.retryCount())
          .param("lastRetry", ts(d.lastRetryAt()))
          .param("completed", ts(d.completedAt()))
          .param("escalated", ts(d.escalatedAt()))
          .param("originEvent", d.originEventId())
          .param("originCorrelation", d.originCorrelationId())
          .update();
    } else {
      int rows =
          jdbc.sql(
                  "UPDATE "
                      + T
                      + "account_deletion SET state = :state, retry_count = :retries,"
                      + " last_retry_at = :lastRetry, completed_at = :completed,"
                      + " escalated_at = :escalated, version = version + 1"
                      + " WHERE job_seeker_id = :id AND version = :version")
              .param("id", d.jobSeekerId().value())
              .param("state", d.state().name())
              .param("retries", d.retryCount())
              .param("lastRetry", ts(d.lastRetryAt()))
              .param("completed", ts(d.completedAt()))
              .param("escalated", ts(d.escalatedAt()))
              .param("version", d.version())
              .update();
      if (rows != 1) {
        throw new OptimisticLockingFailureException(
            "account_deletion " + d.jobSeekerId().value() + " changed concurrently");
      }
    }
    for (PurgeAck a : d.acks()) {
      jdbc.sql(
              "INSERT INTO "
                  + T
                  + "account_deletion_ack (job_seeker_id, context, purged_at, source_event_id,"
                  + " recorded_at) VALUES (:id, :context, :purged, :source, :recorded)"
                  + " ON CONFLICT (job_seeker_id, context) DO NOTHING")
          .param("id", d.jobSeekerId().value())
          .param("context", a.context().name())
          .param("purged", ts(a.purgedAt()))
          .param("source", a.sourceEventId())
          .param("recorded", ts(a.recordedAt()))
          .update();
    }
  }

  @Override
  public List<AccountDeletion> search(AccountDeletionState state, int page, int size) {
    return jdbc.sql(
            "SELECT * FROM "
                + T
                + "account_deletion WHERE "
                + where(state)
                + " ORDER BY requested_at, job_seeker_id LIMIT :limit OFFSET :offset")
        .param("state", state == null ? AccountDeletionState.COMPLETED.name() : state.name())
        .param("limit", size)
        .param("offset", (long) page * size)
        .query(this::row)
        .list();
  }

  @Override
  public long count(AccountDeletionState state) {
    return jdbc.sql("SELECT count(*) FROM " + T + "account_deletion WHERE " + where(state))
        .param("state", state == null ? AccountDeletionState.COMPLETED.name() : state.name())
        .query(Long.class)
        .single();
  }

  @Override
  public List<AccountDeletionRef> findOpen(JobSeekerId after, int limit) {
    return refs(
        "SELECT d.job_seeker_id, d.origin_event_id, d.origin_correlation_id FROM "
            + T
            + "account_deletion d WHERE d.state <> 'COMPLETED'",
        after,
        limit);
  }

  @Override
  public List<AccountDeletionRef> findCompletedAwaitingPurge(JobSeekerId after, int limit) {
    return refs(
        "SELECT d.job_seeker_id, d.origin_event_id, d.origin_correlation_id FROM "
            + T
            + "account_deletion d JOIN "
            + T
            + "job_seeker s ON s.id = d.job_seeker_id WHERE d.state = 'COMPLETED'"
            + " AND s.account_status = 'DELETION_REQUESTED'",
        after,
        limit);
  }

  /** Keyset page on job_seeker_id; ids and origin only, no ack rows. */
  private List<AccountDeletionRef> refs(String select, JobSeekerId after, int limit) {
    return jdbc.sql(
            select
                + " AND (CAST(:after AS uuid) IS NULL OR d.job_seeker_id > CAST(:after AS uuid))"
                + " ORDER BY d.job_seeker_id LIMIT :limit")
        .param("after", after == null ? null : after.value())
        .param("limit", limit)
        .query((rs, i) ->
            new AccountDeletionRef(
                new JobSeekerId(uuid(rs, "job_seeker_id")),
                uuid(rs, "origin_event_id"),
                uuid(rs, "origin_correlation_id")))
        .list();
  }

  private static String where(AccountDeletionState state) {
    return state == null ? "state <> :state" : "state = :state";
  }

  private AccountDeletion row(ResultSet rs, int i) throws SQLException {
    JobSeekerId id = new JobSeekerId(uuid(rs, "job_seeker_id"));
    List<PurgeAck> acks =
        jdbc.sql("SELECT * FROM " + T + "account_deletion_ack WHERE job_seeker_id = :id")
            .param("id", id.value())
            .query((a, j) ->
                new PurgeAck(
                    DeletionContext.valueOf(a.getString("context")),
                    instant(a, "purged_at"),
                    uuid(a, "source_event_id"),
                    instant(a, "recorded_at")))
            .list();
    return AccountDeletion.restore(
        id,
        rs.getLong("version"),
        AccountDeletionState.valueOf(rs.getString("state")),
        instant(rs, "requested_at"),
        instant(rs, "deadline_at"),
        uuid(rs, "origin_event_id"),
        uuid(rs, "origin_correlation_id"),
        acks,
        rs.getInt("retry_count"),
        instant(rs, "last_retry_at"),
        instant(rs, "escalated_at"),
        instant(rs, "completed_at"));
  }
}
