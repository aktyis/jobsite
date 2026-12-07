package org.jobsite.identityaccess.domain.model;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.identityaccess.domain.port.SecretHasher;

/**
 * Single-use, 10-minute ticket for the first-login TOTP enrollment of an administrative user
 * without MFA (package §5.2, INV-BC01-09).
 */
public final class MfaEnrollmentTicket {

  /** Lifetime of a ticket. */
  public static final Duration TTL = Duration.ofMinutes(10);

  private final UUID ticketId;
  private final UserAccountId userAccountId;
  private final String tokenHash;
  private final Instant issuedAt;
  private final Instant expiresAt;
  private Instant consumedAt;

  /** Rehydration constructor. */
  public MfaEnrollmentTicket(
      UUID ticketId,
      UserAccountId userAccountId,
      String tokenHash,
      Instant issuedAt,
      Instant expiresAt,
      Instant consumedAt) {
    this.ticketId = Objects.requireNonNull(ticketId, "ticketId");
    this.userAccountId = Objects.requireNonNull(userAccountId, "userAccountId");
    this.tokenHash = Objects.requireNonNull(tokenHash, "tokenHash");
    this.issuedAt = Objects.requireNonNull(issuedAt, "issuedAt");
    this.expiresAt = Objects.requireNonNull(expiresAt, "expiresAt");
    this.consumedAt = consumedAt;
  }

  /** A new ticket valid for {@link #TTL}. */
  public static MfaEnrollmentTicket issue(
      UUID ticketId, UserAccountId userAccountId, String tokenHash, Instant now) {
    return new MfaEnrollmentTicket(ticketId, userAccountId, tokenHash, now, now.plus(TTL), null);
  }

  /** Unused, unexpired and the secret matches. */
  public boolean isUsable(String secret, SecretHasher hasher, Instant now) {
    return consumedAt == null
        && now.isBefore(expiresAt)
        && secret != null
        && hasher.matches(secret, tokenHash);
  }

  /** Uses the ticket up. */
  public void consume(Instant now) {
    if (consumedAt == null) {
      consumedAt = now;
    }
  }

  public UUID ticketId() {
    return ticketId;
  }

  public UserAccountId userAccountId() {
    return userAccountId;
  }

  public String tokenHash() {
    return tokenHash;
  }

  public Instant issuedAt() {
    return issuedAt;
  }

  public Instant expiresAt() {
    return expiresAt;
  }

  public Instant consumedAt() {
    return consumedAt;
  }

  @Override
  public String toString() {
    return "MfaEnrollmentTicket[" + ticketId + "]";
  }
}
