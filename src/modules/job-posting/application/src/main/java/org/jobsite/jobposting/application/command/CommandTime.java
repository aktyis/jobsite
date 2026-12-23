package org.jobsite.jobposting.application.command;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

/** "Now" and "today" (platform zone, BC07-Q08) for one handler call. */
record CommandTime(Instant now, LocalDate today) {
  static CommandTime of(Clock clock, ZoneId zone) {
    Instant now = clock.instant();
    return new CommandTime(now, LocalDate.ofInstant(now, zone));
  }
}
