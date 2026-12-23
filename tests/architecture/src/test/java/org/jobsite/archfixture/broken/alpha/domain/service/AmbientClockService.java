package org.jobsite.archfixture.broken.alpha.domain.service;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.UUID;
import java.util.function.Supplier;

/** R08: ambient time and randomness. */
public final class AmbientClockService {
  public Instant now() {
    return Instant.now();
  }

  public UUID id() {
    return UUID.randomUUID();
  }

  public ZonedDateTime zoned() {
    return ZonedDateTime.now(ZoneOffset.UTC);
  }

  public Supplier<Instant> lazy() {
    return Instant::now;
  }
}
