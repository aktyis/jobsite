package org.jobsite.identityaccess.infrastructure.persistence;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.identityaccess.domain.model.SessionEndReason;
import org.jobsite.identityaccess.domain.model.SessionId;
import org.jobsite.identityaccess.domain.model.UserSession;
import org.jobsite.identityaccess.domain.repository.UserSessionRepository;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * JDBC implementation of {@link UserSessionRepository} (review S2): activity is written only while
 * the stored session is open, and the first end wins, so a racing request can never revive a
 * session that logout, idle timeout or revocation ended.
 */
public class JdbcUserSessionRepository implements UserSessionRepository {

  private static final String COLUMNS =
      "session_id, user_account_id, created_at, last_seen_at, idle_expires_at, mfa_verified,"
          + " ended_at, end_reason";

  private final JdbcClient jdbc;

  public JdbcUserSessionRepository(JdbcClient jdbc) {
    this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
  }

  @Override
  public Optional<UserSession> findById(SessionId id) {
    return jdbc.sql(
            "SELECT " + COLUMNS + " FROM identity_access.user_session WHERE session_id = :id")
        .param("id", id.value())
        .query((rs, n) -> map(rs))
        .optional();
  }

  @Override
  public List<UserSession> findOpenOf(UserAccountId account) {
    return jdbc.sql(
            "SELECT "
                + COLUMNS
                + " FROM identity_access.user_session WHERE user_account_id = :u"
                + " AND ended_at IS NULL ORDER BY created_at")
        .param("u", account.value())
        .query((rs, n) -> map(rs))
        .list();
  }

  @Override
  public void save(UserSession s) {
    jdbc.sql(
            "INSERT INTO identity_access.user_session ("
                + COLUMNS
                + ") VALUES (:id, :u, :created, :seen, :idle, :mfa, :ended, :reason)"
                + " ON CONFLICT (session_id) DO UPDATE SET"
                + " last_seen_at = CASE WHEN user_session.ended_at IS NULL"
                + "   THEN GREATEST(user_session.last_seen_at, EXCLUDED.last_seen_at)"
                + "   ELSE user_session.last_seen_at END,"
                + " idle_expires_at = CASE WHEN user_session.ended_at IS NULL"
                + "   THEN GREATEST(user_session.idle_expires_at, EXCLUDED.idle_expires_at)"
                + "   ELSE user_session.idle_expires_at END,"
                + " end_reason = COALESCE(user_session.end_reason, EXCLUDED.end_reason),"
                + " ended_at = COALESCE(user_session.ended_at, EXCLUDED.ended_at)")
        .param("id", s.id().value())
        .param("u", s.userAccountId().value())
        .param("created", Sql.ts(s.createdAt()))
        .param("seen", Sql.ts(s.lastSeenAt()))
        .param("idle", Sql.ts(s.idleExpiresAt()))
        .param("mfa", s.mfaVerified())
        .param("ended", Sql.ts(s.endedAt()), Types.TIMESTAMP)
        .param("reason", s.endReason() == null ? null : s.endReason().name(), Types.VARCHAR)
        .update();
  }

  @Override
  public boolean touchIfOpen(UserSession touched) {
    return jdbc.sql(
                "UPDATE identity_access.user_session SET last_seen_at = :seen,"
                    + " idle_expires_at = :idle WHERE session_id = :id AND ended_at IS NULL"
                    + " AND idle_expires_at >= :seen")
            .param("id", touched.id().value())
            .param("seen", Sql.ts(touched.lastSeenAt()))
            .param("idle", Sql.ts(touched.idleExpiresAt()))
            .update()
        == 1;
  }

  static UserSession map(ResultSet rs) throws SQLException {
    String reason = rs.getString("end_reason");
    return new UserSession(
        new SessionId(rs.getObject("session_id", UUID.class)),
        0,
        new UserAccountId(rs.getObject("user_account_id", UUID.class)),
        Sql.instant(rs, "created_at"),
        Sql.instant(rs, "last_seen_at"),
        Sql.instant(rs, "idle_expires_at"),
        rs.getBoolean("mfa_verified"),
        Sql.instant(rs, "ended_at"),
        reason == null ? null : SessionEndReason.valueOf(reason));
  }
}
