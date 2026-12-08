package org.jobsite.identityaccess.infrastructure.persistence;

import java.sql.Types;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.identityaccess.domain.model.MfaEnrollmentTicket;
import org.jobsite.identityaccess.domain.repository.MfaEnrollmentTicketRepository;
import org.springframework.jdbc.core.simple.JdbcClient;

/** JDBC implementation of {@link MfaEnrollmentTicketRepository}; consumption is single use. */
public class JdbcMfaEnrollmentTicketRepository implements MfaEnrollmentTicketRepository {

  private final JdbcClient jdbc;

  public JdbcMfaEnrollmentTicketRepository(JdbcClient jdbc) {
    this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
  }

  @Override
  public Optional<MfaEnrollmentTicket> findById(UUID ticketId) {
    return jdbc.sql(
            "SELECT ticket_id, user_account_id, token_hash, issued_at, expires_at, consumed_at"
                + " FROM identity_access.mfa_enrollment_ticket WHERE ticket_id = :id")
        .param("id", ticketId)
        .query((rs, n) ->
            new MfaEnrollmentTicket(
                rs.getObject("ticket_id", UUID.class),
                new UserAccountId(rs.getObject("user_account_id", UUID.class)),
                rs.getString("token_hash"),
                Sql.instant(rs, "issued_at"),
                Sql.instant(rs, "expires_at"),
                Sql.instant(rs, "consumed_at")))
        .optional();
  }

  @Override
  public void save(MfaEnrollmentTicket t) {
    jdbc.sql(
            "INSERT INTO identity_access.mfa_enrollment_ticket (ticket_id, user_account_id,"
                + " token_hash, issued_at, expires_at, consumed_at) VALUES (:id, :u, :hash,"
                + " :issued, :expires, :consumed) ON CONFLICT (ticket_id) DO UPDATE SET"
                + " consumed_at = COALESCE(mfa_enrollment_ticket.consumed_at, EXCLUDED.consumed_at)")
        .param("id", t.ticketId())
        .param("u", t.userAccountId().value())
        .param("hash", t.tokenHash())
        .param("issued", Sql.ts(t.issuedAt()))
        .param("expires", Sql.ts(t.expiresAt()))
        .param("consumed", Sql.ts(t.consumedAt()), Types.TIMESTAMP)
        .update();
  }

  @Override
  public boolean consumeIfOpen(MfaEnrollmentTicket consumed) {
    return jdbc.sql(
                "UPDATE identity_access.mfa_enrollment_ticket SET consumed_at = :now"
                    + " WHERE ticket_id = :id AND consumed_at IS NULL")
            .param("id", consumed.ticketId())
            .param("now", Sql.ts(consumed.consumedAt()))
            .update()
        == 1;
  }
}
