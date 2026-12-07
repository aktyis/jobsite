package org.jobsite.identityaccess.domain.policy;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;

/**
 * Grace period between #8 and the erasure of contact data (INV-BC01-17, G-EV-06).
 *
 * @param contactGrace 0 to 1440 minutes
 */
public record PurgePolicy(Duration contactGrace) {

  public PurgePolicy {
    Objects.requireNonNull(contactGrace, "contactGrace");
    if (contactGrace.isNegative() || contactGrace.compareTo(Duration.ofDays(1)) > 0) {
      throw new IllegalArgumentException("contactGrace must be 0..1440 minutes");
    }
  }

  /** When an account whose purge starts at {@code now} is purged. */
  public Instant dueAt(Instant now) {
    return now.plus(contactGrace);
  }
}
