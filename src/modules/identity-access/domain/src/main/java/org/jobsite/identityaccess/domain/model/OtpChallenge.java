package org.jobsite.identityaccess.domain.model;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.function.BiPredicate;
import org.jobsite.buildingblocks.domain.AggregateRoot;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;

/**
 * One issued code or token (package §5.2): {@code OPEN → CONSUMED / INVALIDATED}, EXPIRED derived
 * from {@code expiresAt} (INV-BC01-05). Only the hash of the secret is kept.
 */
public final class OtpChallenge extends AggregateRoot<OtpChallengeId> {

  private final UserAccountId userAccountId;
  private final OtpPurpose purpose;
  private final String secretHash;
  private final Instant issuedAt;
  private final Instant expiresAt;
  private int attemptCount;
  private final int maxAttempts;
  private Instant consumedAt;
  private Instant invalidatedAt;

  /** Rehydration and factory constructor. */
  public OtpChallenge(
      OtpChallengeId id,
      long version,
      UserAccountId userAccountId,
      OtpPurpose purpose,
      String secretHash,
      Instant issuedAt,
      Instant expiresAt,
      int attemptCount,
      int maxAttempts,
      Instant consumedAt,
      Instant invalidatedAt) {
    super(id, version);
    this.userAccountId = Objects.requireNonNull(userAccountId, "userAccountId");
    this.purpose = Objects.requireNonNull(purpose, "purpose");
    this.secretHash = Objects.requireNonNull(secretHash, "secretHash");
    this.issuedAt = Objects.requireNonNull(issuedAt, "issuedAt");
    this.expiresAt = Objects.requireNonNull(expiresAt, "expiresAt");
    if (maxAttempts <= 0) {
      throw new IllegalArgumentException("maxAttempts must be > 0");
    }
    this.attemptCount = attemptCount;
    this.maxAttempts = maxAttempts;
    this.consumedAt = consumedAt;
    this.invalidatedAt = invalidatedAt;
  }

  /** A new OPEN challenge valid for {@code ttl}. */
  public static OtpChallenge issue(
      OtpChallengeId id,
      UserAccountId userAccountId,
      OtpPurpose purpose,
      String secretHash,
      Instant now,
      Duration ttl,
      int maxAttempts) {
    return new OtpChallenge(
        id, 0, userAccountId, purpose, secretHash, now, now.plus(ttl), 0, maxAttempts, null, null);
  }

  /** Neither consumed nor invalidated (the predicate of {@code ux_otp_open}). */
  public boolean isOpen() {
    return consumedAt == null && invalidatedAt == null;
  }

  /** Whether the challenge has expired at {@code now}. */
  public boolean isExpired(Instant now) {
    return !now.isBefore(expiresAt);
  }

  /**
   * Checks a code (U03–U06): correct and in time → CONSUMED; expired → {@code OTP_EXPIRED}; wrong →
   * {@code OTP_INVALID} and one more attempt, the last allowed wrong attempt invalidates and
   * answers {@code OTP_ATTEMPTS_EXCEEDED}; not open → {@code OTP_INVALID}.
   */
  public Result<Void> verify(String code, BiPredicate<String, String> hasher, Instant now) {
    if (!isOpen()) {
      return Result.failure(IdentityAccessErrors.otpInvalid());
    }
    if (isExpired(now)) {
      return Result.failure(IdentityAccessErrors.otpExpired());
    }
    if (code != null && hasher.test(code, secretHash)) {
      consumedAt = now;
      return Result.success();
    }
    attemptCount++;
    if (attemptCount >= maxAttempts) {
      invalidatedAt = now;
      return Result.failure(IdentityAccessErrors.otpAttemptsExceeded());
    }
    return Result.failure(IdentityAccessErrors.otpInvalid());
  }

  /** Whether {@code secret} matches, without changing state (MFA challenge tokens). */
  public boolean matches(String secret, BiPredicate<String, String> hasher, Instant now) {
    return isOpen() && !isExpired(now) && secret != null && hasher.test(secret, secretHash);
  }

  /** Marks an open challenge used (single use). */
  public void consume(Instant now) {
    if (isOpen()) {
      consumedAt = now;
    }
  }

  /** Newer challenge, purge start or used up: an open challenge becomes INVALIDATED. */
  public void invalidate(Instant now) {
    if (isOpen()) {
      invalidatedAt = now;
    }
  }

  public UserAccountId userAccountId() {
    return userAccountId;
  }

  public OtpPurpose purpose() {
    return purpose;
  }

  public String secretHash() {
    return secretHash;
  }

  public Instant issuedAt() {
    return issuedAt;
  }

  public Instant expiresAt() {
    return expiresAt;
  }

  public int attemptCount() {
    return attemptCount;
  }

  public int maxAttempts() {
    return maxAttempts;
  }

  public Instant consumedAt() {
    return consumedAt;
  }

  public Instant invalidatedAt() {
    return invalidatedAt;
  }

  @Override
  public String toString() {
    return "OtpChallenge[" + id() + ", " + purpose + "]";
  }
}
