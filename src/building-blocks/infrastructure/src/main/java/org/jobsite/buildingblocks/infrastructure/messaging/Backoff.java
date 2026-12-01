package org.jobsite.buildingblocks.infrastructure.messaging;

import java.time.Duration;
import java.util.List;

/** Retry delays after failed attempt n (Foundations §6.3 item 7): 1 s, 5 s, 30 s, 2 min, 10 min. */
public final class Backoff {

  private static final List<Duration> DELAYS =
      List.of(
          Duration.ofSeconds(1),
          Duration.ofSeconds(5),
          Duration.ofSeconds(30),
          Duration.ofMinutes(2),
          Duration.ofMinutes(10));

  private Backoff() {}

  /** The delay after the {@code attempt}-th failed attempt (1-based); 10 min from the fifth on. */
  public static Duration after(int attempt) {
    if (attempt < 1) {
      throw new IllegalArgumentException("attempt must be >= 1, was " + attempt);
    }
    return DELAYS.get(Math.min(attempt, DELAYS.size()) - 1);
  }
}
