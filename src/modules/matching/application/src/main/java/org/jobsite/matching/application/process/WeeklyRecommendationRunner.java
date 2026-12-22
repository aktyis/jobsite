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

  public WeeklyRecommendationRunner(
      CommandBus commands,
      SeekerMatchingViewRepository seekerViews,
      WeeklyBatchRunRepository runs,
      Clock clock,
      int batch) {
    this.commands = Objects.requireNonNull(commands, "commands");
    this.seekerViews = Objects.requireNonNull(seekerViews, "seekerViews");
    this.runs = Objects.requireNonNull(runs, "runs");
    this.clock = Objects.requireNonNull(clock, "clock");
    this.batch = batch;
  }

  /** Runs (or resumes) the batch of the week that starts on {@code weekOf}. */
  public void run(LocalDate weekOf) {
    WeeklyBatchRun run =
        runs.find(weekOf).orElseGet(() -> new WeeklyBatchRun(weekOf, clock.instant(), null, null));
    if (run.completedAt() != null) {
      return;
    }
    JobSeekerId after = run.lastSeekerId();
    while (true) {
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
