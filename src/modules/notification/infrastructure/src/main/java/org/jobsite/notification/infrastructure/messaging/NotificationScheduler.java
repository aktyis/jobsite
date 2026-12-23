package org.jobsite.notification.infrastructure.messaging;

import java.time.Clock;
import java.time.Duration;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.Objects;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import org.springframework.context.SmartLifecycle;

/**
 * Runs one process on its own daemon thread: after a fixed delay or at the times of a cron
 * expression (UTC). An exception of a run is logged by class only and never cancels the schedule;
 * several nodes may run the same process (the work is claimed in the store).
 */
public class NotificationScheduler implements SmartLifecycle {

  private static final System.Logger LOG = System.getLogger(NotificationScheduler.class.getName());

  private final String name;
  private final Runnable process;
  private final Supplier<Duration> nextDelay;
  private final boolean enabled;
  private ScheduledExecutorService thread;

  private NotificationScheduler(
      String name, Runnable process, Supplier<Duration> nextDelay, boolean enabled) {
    this.name = Objects.requireNonNull(name, "name");
    this.process = Objects.requireNonNull(process, "process");
    this.nextDelay = Objects.requireNonNull(nextDelay, "nextDelay");
    this.enabled = enabled;
  }

  /** A process that runs again {@code delay} after the previous run ended. */
  public static NotificationScheduler fixedDelay(
      String name, Runnable process, Duration delay, boolean enabled) {
    return new NotificationScheduler(name, process, () -> delay, enabled);
  }

  /** A process that runs at the times of a Spring cron expression, evaluated in UTC. */
  public static NotificationScheduler cron(
      String name, Runnable process, String cron, Clock clock, boolean enabled) {
    org.springframework.scheduling.support.CronExpression expression =
        org.springframework.scheduling.support.CronExpression.parse(cron);
    return new NotificationScheduler(
        name,
        process,
        () -> {
          ZonedDateTime now = ZonedDateTime.now(clock.withZone(ZoneOffset.UTC));
          ZonedDateTime next = expression.next(now);
          return next == null ? Duration.ofHours(24) : Duration.between(now, next);
        },
        enabled);
  }

  @Override
  public synchronized void start() {
    if (!enabled || thread != null) {
      return;
    }
    thread =
        Executors.newSingleThreadScheduledExecutor(r -> {
          Thread t = new Thread(r, "notification-" + name);
          t.setDaemon(true);
          return t;
        });
    scheduleNext(thread);
  }

  private void scheduleNext(ScheduledExecutorService executor) {
    long delay = Math.max(1, nextDelay.get().toMillis());
    try {
      var unused = executor.schedule(() -> tick(executor), delay, TimeUnit.MILLISECONDS);
    } catch (java.util.concurrent.RejectedExecutionException e) {
      // stopped
    }
  }

  private void tick(ScheduledExecutorService executor) {
    runOnce();
    scheduleNext(executor);
  }

  /** One run; an exception never cancels the schedule. */
  public void runOnce() {
    try {
      process.run();
    } catch (RuntimeException ex) {
      LOG.log(System.Logger.Level.WARNING, name + " run failed: " + ex.getClass().getName());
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
