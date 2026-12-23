package org.jobsite.matching.infrastructure.messaging;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.temporal.TemporalAdjusters;
import java.util.Objects;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import org.jobsite.matching.application.process.WeeklyRecommendationRunner;
import org.springframework.context.SmartLifecycle;
import org.springframework.scheduling.support.CronExpression;

/**
 * Starts the weekly batch by cron in the configured zone ({@code -} disables it). The week is the
 * Monday on or before the run time in that zone (Q-BC11-P15). Several nodes may fire: the batch is
 * idempotent per seeker and week, and a finished run is skipped.
 */
public class WeeklyRecommendationScheduler implements SmartLifecycle {

  private static final System.Logger LOG =
      System.getLogger(WeeklyRecommendationScheduler.class.getName());

  private final WeeklyRecommendationRunner runner;
  private final String cron;
  private final ZoneId zone;
  private final Clock clock;
  private ScheduledExecutorService thread;

  public WeeklyRecommendationScheduler(
      WeeklyRecommendationRunner runner, String cron, ZoneId zone, Clock clock) {
    this.runner = Objects.requireNonNull(runner, "runner");
    this.cron = Objects.requireNonNull(cron, "cron");
    this.zone = Objects.requireNonNull(zone, "zone");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  /** The Monday of the week that contains {@code now} in {@code zone}. */
  public static LocalDate weekOf(java.time.Instant now, ZoneId zone) {
    return now.atZone(zone).toLocalDate().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
  }

  @Override
  public synchronized void start() {
    if (thread != null || "-".equals(cron)) {
      return;
    }
    CronExpression expression = CronExpression.parse(cron);
    thread =
        Executors.newSingleThreadScheduledExecutor(r -> {
          Thread t = new Thread(r, "matching-weekly");
          t.setDaemon(true);
          return t;
        });
    scheduleNext(expression);
  }

  private synchronized void scheduleNext(CronExpression expression) {
    if (thread == null) {
      return;
    }
    ZonedDateTime now = clock.instant().atZone(zone);
    ZonedDateTime next = expression.next(now);
    if (next == null) {
      return;
    }
    long delay = Math.max(0, Duration.between(now, next).toMillis());
    var unused = thread.schedule(() -> fire(expression), delay, TimeUnit.MILLISECONDS);
  }

  private void fire(CronExpression expression) {
    runOnce();
    scheduleNext(expression);
  }

  /** One batch for the current week; an exception never cancels the schedule. */
  public void runOnce() {
    try {
      runner.run(weekOf(clock.instant(), zone));
    } catch (RuntimeException ex) {
      LOG.log(System.Logger.Level.ERROR, "weekly batch failed: " + ex.getClass().getName());
    }
  }

  @Override
  public synchronized void stop() {
    if (thread != null) {
      thread.shutdownNow();
      thread = null;
    }
  }

  @Override
  public synchronized boolean isRunning() {
    return thread != null;
  }
}
