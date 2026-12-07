package org.jobsite.identityaccess.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.UUID;

/** Row of {@code user_account} (package §11); roles live in {@code role_assignment} (JDBC). */
@Entity(name = "IdentityAccessUserAccount")
@Table(name = "user_account", schema = "identity_access")
public class UserAccountJpaEntity {

  @Id
  @Column(name = "user_account_id")
  UUID userAccountId;

  @Column(name = "account_type", nullable = false)
  String accountType;

  @Column(name = "email")
  String email;

  @Column(name = "mobile")
  String mobile;

  @Column(name = "preferred_language", nullable = false, columnDefinition = "char(2)")
  String preferredLanguage;

  @Column(name = "status", nullable = false)
  String status;

  @Column(name = "email_verified", nullable = false)
  boolean emailVerified;

  @Column(name = "mobile_verified", nullable = false)
  boolean mobileVerified;

  @Column(name = "mfa_enabled", nullable = false)
  boolean mfaEnabled;

  @Column(name = "failed_login_count", nullable = false)
  int failedLoginCount;

  @Column(name = "locked_until")
  Instant lockedUntil;

  @Column(name = "purge_requested_at")
  Instant purgeRequestedAt;

  @Column(name = "purge_due_at")
  Instant purgeDueAt;

  @Column(name = "purge_causation_event_id")
  UUID purgeCausationEventId;

  @Column(name = "purge_correlation_id")
  UUID purgeCorrelationId;

  @Column(name = "created_at", nullable = false)
  Instant createdAt;

  @Column(name = "activated_at")
  Instant activatedAt;

  @Column(name = "purged_at")
  Instant purgedAt;

  @Version
  @Column(name = "version", nullable = false)
  long version;

  protected UserAccountJpaEntity() {}

  UserAccountJpaEntity(UUID userAccountId) {
    this.userAccountId = userAccountId;
  }
}
