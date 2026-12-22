package org.jobsite.activitytracking.infrastructure.messaging;

import java.time.Clock;
import java.time.Duration;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.Objects;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import org.jobsite.activitytracking.application.process.RetentionPurgeProcess;
import org.springframework.context.SmartLifecycle;
import org.springframework.scheduling.support.CronExpression;

/**
 * Triggers the partition maintenance and the retention purge by cron (UTC) on BC-10's own daemon
 * thread; {@code -} disables it. An exception never cancels the schedule. The purge sends its steps
 * as system commands itself (Q-BC01-P02).
 */
public class RetentionPurgeScheduler implements SmartLifecycle {

  private static final System.Logger LOG =
      System.getLogger(RetentionPurgeScheduler.class.getName());

  private final RetentionPurgeProcess process;
  private final ActivityPartitionMaintainer maintainer;
  private final Clock clock;
  private final String cron;
  private ScheduledExecutorService thread;

  public RetentionPurgeScheduler(
      RetentionPurgeProcess process,
      ActivityPartitionMaintainer maintainer,
      Clock clock,
      String cron) {
    this.process = Objects.requireNonNull(process, "process");
    this.maintainer = Objects.requireNonNull(maintainer, "maintainer");
    this.clock = Objects.requireNonNull(clock, "clock");
    this.cron = Objects.requireNonNull(cron, "cron");
  }

  @Override
  public synchronized void start() {
    if (thread != null || "-".equals(cron)) {
      return;
    }
    thread =
        Executors.newSingleThreadScheduledExecutor(r -> {
          Thread t = new Thread(r, "activity-retention-purge");
          t.setDaemon(true);
          return t;
        });
    scheduleNext(CronExpression.parse(cron));
  }

  @SuppressWarnings("FutureReturnValueIgnored") // the tick catches everything itself
  private synchronized void scheduleNext(CronExpression expression) {
    if (thread == null) {
      return;
    }
    ZonedDateTime now = ZonedDateTime.now(ZoneOffset.UTC);
    ZonedDateTime next = expression.next(now);
    if (next == null) {
      return;
    }
    thread.schedule(
        () -> {
          tick();
          scheduleNext(expression);
        },
        Math.max(0, Duration.between(now, next).toMillis()),
        TimeUnit.MILLISECONDS);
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

  /** One run: maintain the partitions, then purge; never throws. */
  public void tick() {
    try {
      maintainer.runOnce();
      process.run(clock.instant());
    } catch (RuntimeException ex) {
      LOG.log(System.Logger.Level.ERROR, "retention purge tick failed: " + ex.getClass().getName());
    }
  }
}
