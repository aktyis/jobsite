package org.jobsite.notification.domain.policy;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/** Backoff 1m, 5m, 15m, 1h, 6h; the delivery is FAILED once {@code maxAttempts} attempts failed. */
public final class DeliveryRetryPolicy {

  private static final List<Duration> BACKOFF =
      List.of(
          Duration.ofMinutes(1),
          Duration.ofMinutes(5),
          Duration.ofMinutes(15),
          Duration.ofHours(1),
          Duration.ofHours(6));

  private final int maxAttempts;

  public DeliveryRetryPolicy(int maxAttempts) {
    if (maxAttempts < 1 || maxAttempts > BACKOFF.size()) {
      throw new IllegalArgumentException("maxAttempts must be 1 to " + BACKOFF.size());
    }
    this.maxAttempts = maxAttempts;
  }

  /** When to try again after {@code attempts} failed attempts; empty means final failure. */
  public Optional<Instant> nextAttempt(int attempts, Instant now) {
    if (attempts >= maxAttempts) {
      return Optional.empty();
    }
    return Optional.of(now.plus(BACKOFF.get(Math.max(attempts, 1) - 1)));
  }
}
