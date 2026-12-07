package org.jobsite.identityaccess.domain.policy;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;

/**
 * Temporary lock after consecutive failed logins (INV-BC01-07).
 *
 * @param maxFailedAttempts failures that lock the account, &gt; 0
 * @param lockDuration how long the lock lasts, &gt; 0
 */
public record LockoutPolicy(int maxFailedAttempts, Duration lockDuration) {

  public LockoutPolicy {
    Objects.requireNonNull(lockDuration, "lockDuration");
    if (maxFailedAttempts <= 0 || lockDuration.isNegative() || lockDuration.isZero()) {
      throw new IllegalArgumentException("lockout policy values must be > 0");
    }
  }

  /** Whether {@code failedCount} consecutive failures lock the account. */
  public boolean shouldLock(int failedCount) {
    return failedCount >= maxFailedAttempts;
  }

  /** End of a lock starting at {@code now}. */
  public Instant lockUntil(Instant now) {
    return now.plus(lockDuration);
  }

  /** Whether a lock until {@code lockedUntil} still holds at {@code now}. */
  public static boolean isLocked(Instant lockedUntil, Instant now) {
    return lockedUntil != null && lockedUntil.isAfter(now);
  }
}
