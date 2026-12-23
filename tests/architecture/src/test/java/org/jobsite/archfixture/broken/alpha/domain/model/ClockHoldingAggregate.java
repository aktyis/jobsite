package org.jobsite.archfixture.broken.alpha.domain.model;

import java.time.Clock;

/** S34b: aggregates receive Instant now; only domain services hold a Clock. */
public final class ClockHoldingAggregate {
  private final Clock clock;

  public ClockHoldingAggregate(Clock clock) {
    this.clock = clock;
  }

  public Clock clock() {
    return clock;
  }
}
