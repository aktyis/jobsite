package org.jobsite.backoffice.infrastructure.persistence;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.jobsite.backoffice.domain.model.AdminAction;
import org.jobsite.backoffice.domain.model.AdminFollowUp;
import org.jobsite.backoffice.domain.model.FollowUpStatus;
import org.jobsite.backoffice.domain.model.PagedItems;
import org.jobsite.backoffice.domain.repository.AdminFollowUpRepository;
import org.jobsite.buildingblocks.sharedkernel.AdminId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Deferred identity-access steps. {@link #claim} locks the row with {@code FOR UPDATE SKIP LOCKED}
 * and re-checks status and due time, so several nodes never attempt the same follow-up. Every time
 * is the caller's (the injected clock), never the database's.
 */
public final class JdbcAdminFollowUpRepository implements AdminFollowUpRepository {

  private static final String COLUMNS =
      "id, correlation_id, action, target_user_account_id, reason_code, admin_id, status, attempts,"
          + " next_attempt_at, last_error, created_at";

  private static final RowMapper<AdminFollowUp> MAPPER =
      (rs, n) ->
          new AdminFollowUp(
              Sql.uuid(rs, "id"),
              Sql.uuid(rs, "correlation_id"),
              AdminAction.valueOf(rs.getString("action")),
              new UserAccountId(Sql.uuid(rs, "target_user_account_id")),
              rs.getString("reason_code"),
              new AdminId(Sql.uuid(rs, "admin_id")),
              FollowUpStatus.valueOf(rs.getString("status")),
              rs.getInt("attempts"),
              Sql.instant(rs, "next_attempt_at"),
              rs.getString("last_error"),
              Sql.instant(rs, "created_at"));

  private final JdbcClient jdbc;
  private final Clock clock;

  public JdbcAdminFollowUpRepository(JdbcClient jdbc, Clock clock) {
    this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  @Override
  public boolean insertIfAbsent(AdminFollowUp f) {
    return jdbc.sql(
                "INSERT INTO "
                    + Sql.T
                    + "admin_follow_up ("
                    + COLUMNS
                    + ", updated_at) VALUES (:id, :correlation, :action, :target, :reasonCode,"
                    + " :admin, :status, :attempts, :next, :error, :created, :updated) ON CONFLICT"
                    + " (correlation_id, action, target_user_account_id) DO NOTHING")
            .param("id", f.id())
            .param("correlation", f.correlationId())
            .param("action", f.action().name())
            .param("target", f.targetUserAccountId().value())
            .param("reasonCode", f.reasonCode())
            .param("admin", f.adminId().value())
            .param("status", f.status().name())
            .param("attempts", f.attempts())
            .param("next", Sql.ts(f.nextAttemptAt()))
            .param("error", f.lastError())
            .param("created", Sql.ts(f.createdAt()))
            .param("updated", Sql.ts(clock.instant()))
            .update()
        == 1;
  }

  @Override
  public Optional<AdminFollowUp> findById(UUID id) {
    return jdbc.sql("SELECT " + COLUMNS + " FROM " + Sql.T + "admin_follow_up WHERE id = :id")
        .param("id", id)
        .query(MAPPER)
        .optional();
  }

  @Override
  public List<UUID> findDueIds(Instant now, int limit) {
    return jdbc.sql(
            "SELECT id FROM "
                + Sql.T
                + "admin_follow_up WHERE status = 'PENDING' AND next_attempt_at <= :now ORDER BY"
                + " next_attempt_at, created_at LIMIT :limit")
        .param("now", Sql.ts(now))
        .param("limit", limit)
        .query(UUID.class)
        .list();
  }

  @Override
  public Optional<AdminFollowUp> claim(UUID id, Instant now) {
    return jdbc.sql(
            "SELECT "
                + COLUMNS
                + " FROM "
                + Sql.T
                + "admin_follow_up WHERE id = :id AND status = 'PENDING' AND next_attempt_at <="
                + " :now FOR UPDATE SKIP LOCKED")
        .param("id", id)
        .param("now", Sql.ts(now))
        .query(MAPPER)
        .optional();
  }

  @Override
  public void save(AdminFollowUp f) {
    jdbc.sql(
            "UPDATE "
                + Sql.T
                + "admin_follow_up SET status = :status, attempts = :attempts, next_attempt_at ="
                + " :next, last_error = :error, updated_at = :updated WHERE id = :id")
        .param("status", f.status().name())
        .param("attempts", f.attempts())
        .param("next", Sql.ts(f.nextAttemptAt()))
        .param("error", f.lastError())
        .param("updated", Sql.ts(clock.instant()))
        .param("id", f.id())
        .update();
  }

  @Override
  public PagedItems<AdminFollowUp> page(FollowUpStatus status, int page, int size) {
    String where = status == null ? "" : " WHERE status = :status";
    var count = jdbc.sql("SELECT count(*) FROM " + Sql.T + "admin_follow_up" + where);
    var select =
        jdbc.sql(
            "SELECT "
                + COLUMNS
                + " FROM "
                + Sql.T
                + "admin_follow_up"
                + where
                + " ORDER BY created_at DESC, id LIMIT :limit OFFSET :offset");
    if (status != null) {
      count = count.param("status", status.name());
      select = select.param("status", status.name());
    }
    long total = count.query(Long.class).single();
    List<AdminFollowUp> items =
        select.param("limit", size).param("offset", (long) page * size).query(MAPPER).list();
    return new PagedItems<>(items, total);
  }
}
