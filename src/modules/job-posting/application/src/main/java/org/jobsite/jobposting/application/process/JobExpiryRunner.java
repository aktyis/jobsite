package org.jobsite.jobposting.application.process;

import java.time.Clock;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.application.MessageContext;
import org.jobsite.buildingblocks.domain.IdGenerator;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.jobposting.application.JobPostingSettings;
import org.jobsite.jobposting.application.command.ExpireJobPostingCommand;
import org.jobsite.jobposting.domain.repository.JobPostingRepository;

/**
 * Hourly expiry (US-40, package §7): finds due postings in batches and sends one top-level {@code
 * ExpireJobPosting} per posting, so each posting is its own transaction (R-SAGA-7).
 */
public final class JobExpiryRunner {

  private static final System.Logger LOG = System.getLogger(JobExpiryRunner.class.getName());

  private final CommandBus commands;
  private final JobPostingRepository postings;
  private final JobPostingSettings settings;
  private final Clock clock;
  private final IdGenerator ids;

  public JobExpiryRunner(
      CommandBus commands,
      JobPostingRepository postings,
      JobPostingSettings settings,
      Clock clock,
      IdGenerator ids) {
    this.commands = Objects.requireNonNull(commands, "commands");
    this.postings = Objects.requireNonNull(postings, "postings");
    this.settings = Objects.requireNonNull(settings, "settings");
    this.clock = Objects.requireNonNull(clock, "clock");
    this.ids = Objects.requireNonNull(ids, "ids");
  }

  /** Expires every due posting; returns how many were expired. */
  public int runOnce() {
    LocalDate today = LocalDate.ofInstant(clock.instant(), settings.zone());
    Set<JobPostingId> tried = new HashSet<>();
    int expired = 0;
    while (true) {
      List<JobPostingId> due =
          postings.findExpiryDue(today, settings.expiryBatch()).stream()
              .filter(id -> !tried.contains(id))
              .toList();
      if (due.isEmpty()) {
        return expired;
      }
      for (JobPostingId id : due) {
        tried.add(id);
        try {
          Result<Void> r =
              commands.send(new ExpireJobPostingCommand(id), MessageContext.system(ids.newUuid(), null));
          if (r.isSuccess()) {
            expired++;
          } else {
            LOG.log(
                System.Logger.Level.DEBUG,
                "expiry skipped: jobPostingId={0} code={1}",
                id.value(),
                r.error().code());
          }
        } catch (RuntimeException ex) {
          LOG.log(
              System.Logger.Level.WARNING,
              "expiry failed: jobPostingId={0} error={1}",
              id.value(),
              ex.getClass().getSimpleName());
        }
      }
    }
  }
}
