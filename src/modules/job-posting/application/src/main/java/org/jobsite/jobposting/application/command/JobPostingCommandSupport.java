package org.jobsite.jobposting.application.command;

import java.time.Clock;
import java.time.LocalDate;
import org.jobsite.jobposting.application.JobPostingSettings;

/** "Now" and "today" (platform zone, BC07-Q08) for one handler call. */
record CommandTime(java.time.Instant now, LocalDate today) {
  static CommandTime of(Clock clock, JobPostingSettings settings) {
    java.time.Instant now = clock.instant();
    return new CommandTime(now, LocalDate.ofInstant(now, settings.zone()));
  }
}
