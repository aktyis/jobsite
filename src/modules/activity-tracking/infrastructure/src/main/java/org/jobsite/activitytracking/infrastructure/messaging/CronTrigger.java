package org.jobsite.activitytracking.infrastructure.messaging;

import java.time.Clock;
import java.time.Duration;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.Objects;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import org.springframework.context.SmartLifecycle;
import org.springframework.scheduling.support.CronExpression;

/**
 * Runs a task by cron (UTC, on the injected clock) on its own daemon thread; {@code -} disables it.
 * The task must not throw; if it does, the exception is logged and the schedule goes on.
 */
public class CronTrigger implements SmartLifecycle {

  private static final System.Logger LOG = System.getLogger(CronTrigger.class.getName());

  private final String threadName;
  private final String cron;
  private final Clock clock;
  private final boolean runAtStart;
  private final Runnable task;
  private ScheduledExecutorService thread;

  /**
   * @param runAtStart also run the task once right after start (not for a disabled trigger)
   */
  public CronTrigger(
      String threadName, String cron, Clock clock, boolean runAtStart, Runnable task) {
    this.threadName = Objects.requireNonNull(threadName, "threadName");
    this.cron = Objects.requireNonNull(cron, "cron");
    this.clock = Objects.requireNonNull(clock, "clock");
    this.runAtStart = runAtStart;
    this.task = Objects.requireNonNull(task, "task");
  }

  @Override
  public synchronized void start() {
    if (thread != null || "-".equals(cron)) {
      return;
    }
    CronExpression expression = CronExpression.parse(cron);
    thread =
        Executors.newSingleThreadScheduledExecutor(r -> {
          Thread t = new Thread(r, threadName);
          t.setDaemon(true);
          return t;
        });
    if (runAtStart) {
      submit(expression, 0);
    } else {
      scheduleNext(expression);
    }
  }

  private synchronized void scheduleNext(CronExpression expression) {
    if (thread == null) {
      return;
    }
    ZonedDateTime now = clock.instant().atZone(ZoneOffset.UTC);
    ZonedDateTime next = expression.next(now);
    if (next == null) {
      return;
    }
    submit(expression, Math.max(0, Duration.between(now, next).toMillis()));
  }

  @SuppressWarnings("FutureReturnValueIgnored") // run() catches everything itself
  private synchronized void submit(CronExpression expression, long delayMillis) {
    thread.schedule(() -> run(expression), delayMillis, TimeUnit.MILLISECONDS);
  }

  private void run(CronExpression expression) {
    try {
      task.run();
    } catch (RuntimeException ex) {
      LOG.log(System.Logger.Level.ERROR, threadName + " failed: " + ex.getClass().getName());
    }
    scheduleNext(expression);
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
