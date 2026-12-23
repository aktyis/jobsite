package org.jobsite.backoffice.infrastructure.messaging;

import java.time.Duration;
import java.util.Objects;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import org.jobsite.backoffice.application.process.VerificationQueueAgeMonitor;
import org.springframework.context.SmartLifecycle;

/** Runs the queue age monitor at a fixed delay. */
public class VerificationQueueAgeScheduler implements SmartLifecycle {

  private static final System.Logger LOG =
      System.getLogger(VerificationQueueAgeScheduler.class.getName());

  private final VerificationQueueAgeMonitor monitor;
  private final Duration delay;
  private ScheduledExecutorService thread;

  public VerificationQueueAgeScheduler(VerificationQueueAgeMonitor monitor, Duration delay) {
    this.monitor = Objects.requireNonNull(monitor, "monitor");
    this.delay = Objects.requireNonNull(delay, "delay");
  }

  @Override
  public synchronized void start() {
    if (thread != null) {
      return;
    }
    thread =
        Executors.newSingleThreadScheduledExecutor(r -> {
          Thread t = new Thread(r, "back-office-queue-age");
          t.setDaemon(true);
          return t;
        });
    var unused =
        thread.scheduleWithFixedDelay(
            this::runOnce, delay.toMillis(), delay.toMillis(), TimeUnit.MILLISECONDS);
  }

  /** One tick; an exception never cancels the schedule. */
  public void runOnce() {
    try {
      monitor.run();
    } catch (RuntimeException ex) {
      LOG.log(
          System.Logger.Level.WARNING,
          "back-office-queue-age run failed: " + ex.getClass().getName());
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
