package org.jobsite.archfixture.kernel.testing;

import java.time.Instant;

public final class FixtureClock {
  public Instant now() {
    return Instant.EPOCH;
  }
}
