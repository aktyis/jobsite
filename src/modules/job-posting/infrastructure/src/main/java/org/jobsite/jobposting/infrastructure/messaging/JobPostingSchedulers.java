package org.jobsite.jobposting.infrastructure.messaging;

import java.time.Duration;
import java.time.ZoneId;
import java.util.Objects;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.jobsite.jobposting.application.process.EmployerPostingPauseWorker;
import org.jobsite.jobposting.application.process.JobExpiryRunner;
import org.jobsite.jobposting.application.process.RetiredCodeFlagWorker;
import org.springframework.context.SmartLifecycle;
import org.springframework.scheduling.support.CronExpression;

/**
 * Triggers of the expiry runner (cron, {@code -} disables it) and of the two fixed-delay workers on
 * BC-07's own daemon threads, so a slow batch never holds a thread of another module.
 */
public class JobPostingSchedulers implements SmartLifecycle {

  private static final System.Logger LOG = System.getLogger(JobPostingSchedulers.class.getName());

  private final JobExpiryRunner expiry;
  private final EmployerPostingPauseWorker pause;
  private final RetiredCodeFlagWorker flags;
  private final String cron;
  private final ZoneId zone;
  private final Duration pauseDelay;
  private final Duration flagDelay;
  private ScheduledExecutorService threads;

  public JobPostingSchedulers(
      JobExpiryRunner expiry,
      EmployerPostingPauseWorker pause,
      RetiredCodeFlagWorker flags,
      String cron,
      ZoneId zone,
      Duration pauseDelay,
      Duration flagDelay) {
    this.expiry = Objects.requireNonNull(expiry, "expiry");
    this.pause = Objects.requireNonNull(pause, "pause");
    this.flags = Objects.requireNonNull(flags, "flags");
    this.cron = Objects.requireNonNull(cron, "cron");
    this.zone = Objects.requireNonNull(zone, "zone");
    this.pauseDelay = Objects.requireNonNull(pauseDelay, "pauseDelay");
    this.flagDelay = Objects.requireNonNull(flagDelay, "flagDelay");
  }

  @Override
  public synchronized void start() {
    if (threads != null) {
      return;
    }
    AtomicInteger n = new AtomicInteger();
    threads =
        Executors.newScheduledThreadPool(
            3,
            r -> {
              Thread t = new Thread(r, "job-posting-" + n.incrementAndGet());
              t.setDaemon(true);
              return t;
            });
    if (!"-".equals(cron)) {
      scheduleExpiry(CronExpression.parse(cron));
    }
    threads.scheduleWithFixedDelay(
        this::runPause, pauseDelay.toMillis(), pauseDelay.toMillis(), TimeUnit.MILLISECONDS);
    threads.scheduleWithFixedDelay(
        this::runFlags, flagDelay.toMillis(), flagDelay.toMillis(), TimeUnit.MILLISECONDS);
  }

  private void scheduleExpiry(CronExpression expression) {
    java.time.ZonedDateTime now = java.time.ZonedDateTime.now(zone);
    java.time.ZonedDateTime next = expression.next(now);
    if (next == null) {
      return;
    }
    long delay = Math.max(0, Duration.between(now, next).toMillis());
    synchronized (this) {
      if (threads == null) {
        return;
      }
      threads.schedule(
          () -> {
            runExpiry();
            scheduleExpiry(expression);
          },
          delay,
          TimeUnit.MILLISECONDS);
    }
  }

  @Override
  public synchronized void stop() {
    if (threads != null) {
      threads.shutdownNow();
      threads = null;
    }
  }

  @Override
  public synchronized boolean isRunning() {
    return threads != null;
  }

  /** One expiry run; never lets an exception cancel the schedule. */
  public void runExpiry() {
    try {
      expiry.runOnce();
    } catch (RuntimeException ex) {
      LOG.log(System.Logger.Level.WARNING, "expiry run failed: {0}", ex.getClass().getName());
    }
  }

  /** One pause worker run. */
  public void runPause() {
    try {
      pause.runOnce();
    } catch (RuntimeException ex) {
      LOG.log(System.Logger.Level.WARNING, "pause run failed: {0}", ex.getClass().getName());
    }
  }

  /** One flag worker run. */
  public void runFlags() {
    try {
      flags.runOnce();
    } catch (RuntimeException ex) {
      LOG.log(System.Logger.Level.WARNING, "flag run failed: {0}", ex.getClass().getName());
    }
  }
}
