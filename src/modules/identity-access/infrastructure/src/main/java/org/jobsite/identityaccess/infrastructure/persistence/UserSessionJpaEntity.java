package org.jobsite.identityaccess.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/** Row of {@code user_session} (package §11). */
@Entity(name = "IdentityAccessUserSession")
@Table(name = "user_session", schema = "identity_access")
public class UserSessionJpaEntity {

  @Id
  @Column(name = "session_id")
  UUID sessionId;

  @Column(name = "user_account_id", nullable = false)
  UUID userAccountId;

  @Column(name = "created_at", nullable = false)
  Instant createdAt;

  @Column(name = "last_seen_at", nullable = false)
  Instant lastSeenAt;

  @Column(name = "idle_expires_at", nullable = false)
  Instant idleExpiresAt;

  @Column(name = "mfa_verified", nullable = false)
  boolean mfaVerified;

  @Column(name = "ended_at")
  Instant endedAt;

  @Column(name = "end_reason")
  String endReason;

  protected UserSessionJpaEntity() {}

  UserSessionJpaEntity(UUID sessionId) {
    this.sessionId = sessionId;
  }
}
