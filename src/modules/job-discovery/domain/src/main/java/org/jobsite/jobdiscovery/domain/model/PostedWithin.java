package org.jobsite.jobdiscovery.domain.model;

import java.time.Duration;

/** Allowed values of the "date posted" filter (BC12-Q10). */
public enum PostedWithin {
  LAST_24_HOURS(Duration.ofHours(24)),
  LAST_7_DAYS(Duration.ofDays(7)),
  LAST_30_DAYS(Duration.ofDays(30));

  private final Duration period;

  PostedWithin(Duration period) {
    this.period = period;
  }

  /** How far back a posting may have been published. */
  public Duration period() {
    return period;
  }
}
