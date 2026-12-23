package org.jobsite.matching.application.process;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.matching.application.command.IssueWeeklyRecommendationsForSeeker;
import org.jobsite.matching.domain.model.RecommendationId;
import org.jobsite.matching.domain.model.SeekerMatchingView;
import org.jobsite.matching.domain.model.WeeklyBatchRun;
import org.jobsite.matching.domain.repository.SeekerMatchingViewRepository;
import org.jobsite.matching.domain.repository.WeeklyBatchRunRepository;

/**
 * The weekly batch: one command (one transaction) per active seeker with a profile, in batches,
 * resumable through {@code weekly_batch_run} and idempotent per seeker and week.
 */
public final class WeeklyRecommendationRunner {

  private static final System.Logger LOG =
      System.getLogger(WeeklyRecommendationRunner.class.getName());

  private final CommandBus commands;
  private final SeekerMatchingViewRepository seekerViews;
  private final WeeklyBatchRunRepository runs;
  private final Clock clock;
  private final int batch;
  private final String owner;

  public WeeklyRecommendationRunner(
      CommandBus commands,
      SeekerMatchingViewRepository seekerViews,
      WeeklyBatchRunRepository runs,
      Clock clock,
      int batch,
      String owner) {
    this.owner = Objects.requireNonNull(owner, "owner");
    this.commands = Objects.requireNonNull(commands, "commands");
    this.seekerViews = Objects.requireNonNull(seekerViews, "seekerViews");
    this.runs = Objects.requireNonNull(runs, "runs");
    this.clock = Objects.requireNonNull(clock, "clock");
    this.batch = batch;
  }

  /** A node that stops renewing its claim for this long loses the week to another node. */
  static final java.time.Duration CLAIM_LEASE = java.time.Duration.ofMinutes(10);

  /**
   * Runs (or resumes) the batch of the week that starts on {@code weekOf}. One node at a time: the
   * week is claimed with a lease that is renewed for every page; a node that cannot claim returns.
   */
  public void run(LocalDate weekOf) {
    if (!claim(weekOf)) {
      return;
    }
    WeeklyBatchRun run =
        runs.find(weekOf).orElseGet(() -> new WeeklyBatchRun(weekOf, clock.instant(), null, null));
    if (run.completedAt() != null) {
      return;
    }
    JobSeekerId after = run.lastSeekerId();
    while (true) {
      if (!claim(weekOf)) {
        return;
      }
      List<SeekerMatchingView> page = seekerViews.findActiveWithProfile(after, batch);
      for (SeekerMatchingView view : page) {
        issue(view.jobSeekerId(), weekOf);
        after = view.jobSeekerId();
      }
      Instant now = clock.instant();
      boolean last = page.size() < batch;
      run = new WeeklyBatchRun(weekOf, run.startedAt(), after, last ? now : null);
      runs.save(run);
      if (last) {
        return;
      }
    }
  }

  private boolean claim(LocalDate weekOf) {
    Instant now = clock.instant();
    return runs.tryClaim(weekOf, owner, now, now.plus(CLAIM_LEASE));
  }

  private void issue(JobSeekerId seeker, LocalDate weekOf) {
    try {
      Result<List<RecommendationId>> result =
          commands.send(new IssueWeeklyRecommendationsForSeeker(seeker, weekOf));
      if (!result.isSuccess()) {
        LOG.log(
            System.Logger.Level.WARNING,
            "weekly recommendations failed: jobSeekerId="
                + seeker.value()
                + " error="
                + result.error().code());
      }
    } catch (RuntimeException e) {
      LOG.log(
          System.Logger.Level.WARNING,
          "weekly recommendations failed: jobSeekerId="
              + seeker.value()
              + " error="
              + e.getClass().getSimpleName());
    }
  }
}
