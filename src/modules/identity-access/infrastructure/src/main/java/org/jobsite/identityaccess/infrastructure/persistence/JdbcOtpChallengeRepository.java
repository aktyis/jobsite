package org.jobsite.identityaccess.infrastructure.persistence;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.identityaccess.domain.model.OtpChallenge;
import org.jobsite.identityaccess.domain.model.OtpChallengeId;
import org.jobsite.identityaccess.domain.model.OtpPurpose;
import org.jobsite.identityaccess.domain.repository.OtpChallengeRepository;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * JDBC implementation of {@link OtpChallengeRepository} (P3-BC01-CR-B1): every state change of an
 * existing row is a conditional or monotonic UPDATE, so concurrent requests are all counted and a
 * stale copy can never reopen, un-consume or un-count a challenge.
 */
public class JdbcOtpChallengeRepository implements OtpChallengeRepository {

  private static final String COLUMNS =
      "challenge_id, user_account_id, purpose, secret_hash, issued_at, expires_at, attempt_count,"
          + " max_attempts, consumed_at, invalidated_at";

  private final JdbcClient jdbc;

  public JdbcOtpChallengeRepository(JdbcClient jdbc) {
    this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
  }

  @Override
  public Optional<OtpChallenge> findById(OtpChallengeId id) {
    return jdbc.sql(
            "SELECT " + COLUMNS + " FROM identity_access.otp_challenge WHERE challenge_id = :id")
        .param("id", id.value())
        .query((rs, n) -> map(rs))
        .optional();
  }

  @Override
  public Optional<OtpChallenge> findOpen(UserAccountId account, OtpPurpose purpose) {
    return jdbc.sql(
            "SELECT "
                + COLUMNS
                + " FROM identity_access.otp_challenge WHERE user_account_id = :u AND purpose = :p"
                + " AND consumed_at IS NULL AND invalidated_at IS NULL")
        .param("u", account.value())
        .param("p", purpose.name())
        .query((rs, n) -> map(rs))
        .optional();
  }

  @Override
  public List<OtpChallenge> findIssuedSince(
      UserAccountId account, OtpPurpose purpose, Instant since) {
    return jdbc.sql(
            "SELECT "
                + COLUMNS
                + " FROM identity_access.otp_challenge WHERE user_account_id = :u AND purpose = :p"
                + " AND issued_at >= :s ORDER BY issued_at DESC")
        .param("u", account.value())
        .param("p", purpose.name())
        .param("s", Sql.ts(since))
        .query((rs, n) -> map(rs))
        .list();
  }

  /** Insert, or a monotonic merge: counts never decrease, consumed/invalidated never clear. */
  @Override
  public void save(OtpChallenge c) {
    jdbc.sql(
            "INSERT INTO identity_access.otp_challenge ("
                + COLUMNS
                + ") VALUES (:id, :u, :p, :hash, :issued, :expires, :attempts, :max, :consumed,"
                + " :invalidated) ON CONFLICT (challenge_id) DO UPDATE SET"
                + " attempt_count = GREATEST(otp_challenge.attempt_count, EXCLUDED.attempt_count),"
                + " consumed_at = CASE WHEN otp_challenge.invalidated_at IS NULL"
                + "   THEN COALESCE(otp_challenge.consumed_at, EXCLUDED.consumed_at)"
                + "   ELSE otp_challenge.consumed_at END,"
                + " invalidated_at = CASE WHEN otp_challenge.consumed_at IS NULL"
                + "   THEN COALESCE(otp_challenge.invalidated_at, EXCLUDED.invalidated_at)"
                + "   ELSE otp_challenge.invalidated_at END")
        .param("id", c.id().value())
        .param("u", c.userAccountId().value())
        .param("p", c.purpose().name())
        .param("hash", c.secretHash())
        .param("issued", Sql.ts(c.issuedAt()))
        .param("expires", Sql.ts(c.expiresAt()))
        .param("attempts", c.attemptCount())
        .param("max", c.maxAttempts())
        .param("consumed", Sql.ts(c.consumedAt()), Types.TIMESTAMP)
        .param("invalidated", Sql.ts(c.invalidatedAt()), Types.TIMESTAMP)
        .update();
  }

  @Override
  public Optional<OtpChallenge> recordFailedAttempt(OtpChallenge afterVerify, Instant now) {
    return jdbc.sql(
            "UPDATE identity_access.otp_challenge SET attempt_count = attempt_count + 1,"
                + " invalidated_at = CASE WHEN attempt_count + 1 >= max_attempts THEN CAST(:now AS timestamptz)"
                + " ELSE NULL END"
                + " WHERE challenge_id = :id AND consumed_at IS NULL AND invalidated_at IS NULL"
                + " RETURNING "
                + COLUMNS)
        .param("id", afterVerify.id().value())
        .param("now", Sql.ts(now))
        .query((rs, n) -> map(rs))
        .optional();
  }

  @Override
  public boolean consumeIfOpen(OtpChallenge consumed, Instant now) {
    return jdbc.sql(
                "UPDATE identity_access.otp_challenge SET consumed_at = :now"
                    + " WHERE challenge_id = :id AND consumed_at IS NULL AND invalidated_at IS NULL")
            .param("id", consumed.id().value())
            .param("now", Sql.ts(now))
            .update()
        == 1;
  }

  @Override
  public void deleteAllOf(UserAccountId account) {
    jdbc.sql("DELETE FROM identity_access.otp_challenge WHERE user_account_id = :u")
        .param("u", account.value())
        .update();
  }

  static OtpChallenge map(ResultSet rs) throws SQLException {
    return new OtpChallenge(
        new OtpChallengeId(rs.getObject("challenge_id", UUID.class)),
        0,
        new UserAccountId(rs.getObject("user_account_id", UUID.class)),
        OtpPurpose.valueOf(rs.getString("purpose")),
        rs.getString("secret_hash"),
        Sql.instant(rs, "issued_at"),
        Sql.instant(rs, "expires_at"),
        rs.getInt("attempt_count"),
        rs.getInt("max_attempts"),
        Sql.instant(rs, "consumed_at"),
        Sql.instant(rs, "invalidated_at"));
  }
}
