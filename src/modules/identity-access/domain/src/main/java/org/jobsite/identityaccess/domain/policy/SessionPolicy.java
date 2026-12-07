package org.jobsite.identityaccess.domain.policy;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;

/**
 * Idle timeout and warning (INV-BC01-10).
 *
 * @param idleTimeout idle time after which a session expires
 * @param warningBefore how long before expiry the client warns; less than {@code idleTimeout}
 */
public record SessionPolicy(Duration idleTimeout, Duration warningBefore) {

  public SessionPolicy {
    Objects.requireNonNull(idleTimeout, "idleTimeout");
    Objects.requireNonNull(warningBefore, "warningBefore");
    if (warningBefore.compareTo(idleTimeout) >= 0) {
      throw new IllegalArgumentException("warningBefore must be < idleTimeout");
    }
  }

  /** Idle expiry after activity at {@code now}. */
  public Instant nextIdleExpiry(Instant now) {
    return now.plus(idleTimeout);
  }

  /** When the client should warn for a session expiring at {@code idleExpiresAt}. */
  public Instant warnAt(Instant idleExpiresAt) {
    return idleExpiresAt.minus(warningBefore);
  }
}
