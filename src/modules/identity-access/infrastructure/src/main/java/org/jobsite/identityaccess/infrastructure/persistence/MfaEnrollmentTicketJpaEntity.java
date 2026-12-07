package org.jobsite.identityaccess.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/** Row of {@code mfa_enrollment_ticket} (package §11). */
@Entity(name = "IdentityAccessMfaEnrollmentTicket")
@Table(name = "mfa_enrollment_ticket", schema = "identity_access")
public class MfaEnrollmentTicketJpaEntity {

  @Id
  @Column(name = "ticket_id")
  UUID ticketId;

  @Column(name = "user_account_id", nullable = false)
  UUID userAccountId;

  @Column(name = "token_hash", nullable = false)
  String tokenHash;

  @Column(name = "issued_at", nullable = false)
  Instant issuedAt;

  @Column(name = "expires_at", nullable = false)
  Instant expiresAt;

  @Column(name = "consumed_at")
  Instant consumedAt;

  protected MfaEnrollmentTicketJpaEntity() {}

  MfaEnrollmentTicketJpaEntity(UUID ticketId) {
    this.ticketId = ticketId;
  }
}
