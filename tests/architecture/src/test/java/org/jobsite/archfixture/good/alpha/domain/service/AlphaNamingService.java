package org.jobsite.archfixture.good.alpha.domain.service;

import java.time.Clock;
import java.time.Instant;
import org.jobsite.archfixture.good.alpha.domain.model.AlphaName;

public final class AlphaNamingService {
  private final Clock clock;

  public AlphaNamingService(Clock clock) {
    this.clock = clock;
  }

  public AlphaName stamped(String base) {
    return new AlphaName(base + "@" + Instant.now(clock));
  }
}
