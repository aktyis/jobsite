package org.jobsite.backoffice.domain.policy;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;

/**
 * The verification SLA in working days (INV-BC14-15): Sunday to Thursday in UTC are working days.
 * The deadline is found by moving day by day and counting each day that is a working day, keeping
 * the time of day: a case queued Sunday 10:00 is due next Sunday 10:00 for 5 working days.
 */
public final class VerificationSlaPolicy {

  private VerificationSlaPolicy() {}

  public static Instant deadline(Instant enqueuedAt, int workingDays) {
    if (workingDays < 0) {
      throw new IllegalArgumentException("workingDays must be >= 0");
    }
    OffsetDateTime at = enqueuedAt.atOffset(ZoneOffset.UTC);
    int counted = 0;
    while (counted < workingDays) {
      at = at.plusDays(1);
      if (isWorkingDay(at.getDayOfWeek())) {
        counted++;
      }
    }
    return at.toInstant();
  }

  static boolean isWorkingDay(DayOfWeek day) {
    return day != DayOfWeek.FRIDAY && day != DayOfWeek.SATURDAY;
  }
}
