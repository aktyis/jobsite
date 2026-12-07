package org.jobsite.identityaccess.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/** Row of {@code otp_challenge} (package §11). */
@Entity(name = "IdentityAccessOtpChallenge")
@Table(name = "otp_challenge", schema = "identity_access")
public class OtpChallengeJpaEntity {

  @Id
  @Column(name = "challenge_id")
  UUID challengeId;

  @Column(name = "user_account_id", nullable = false)
  UUID userAccountId;

  @Column(name = "purpose", nullable = false)
  String purpose;

  @Column(name = "secret_hash", nullable = false)
  String secretHash;

  @Column(name = "issued_at", nullable = false)
  Instant issuedAt;

  @Column(name = "expires_at", nullable = false)
  Instant expiresAt;

  @Column(name = "attempt_count", nullable = false)
  int attemptCount;

  @Column(name = "max_attempts", nullable = false)
  int maxAttempts;

  @Column(name = "consumed_at")
  Instant consumedAt;

  @Column(name = "invalidated_at")
  Instant invalidatedAt;

  protected OtpChallengeJpaEntity() {}

  OtpChallengeJpaEntity(UUID challengeId) {
    this.challengeId = challengeId;
  }
}
