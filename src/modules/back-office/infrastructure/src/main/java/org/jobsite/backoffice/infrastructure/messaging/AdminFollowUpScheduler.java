package org.jobsite.backoffice.infrastructure.messaging;

import java.time.Duration;
import java.util.Objects;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import org.jobsite.backoffice.application.process.AdminFollowUpRetrier;
import org.springframework.context.SmartLifecycle;

/** Retries the due IAM follow-ups at a fixed delay (several nodes may run it). */
public class AdminFollowUpScheduler implements SmartLifecycle {

  private static final System.Logger LOG = System.getLogger(AdminFollowUpScheduler.class.getName());

  private final AdminFollowUpRetrier retrier;
  private final Duration delay;
  private ScheduledExecutorService thread;

  public AdminFollowUpScheduler(AdminFollowUpRetrier retrier, Duration delay) {
    this.retrier = Objects.requireNonNull(retrier, "retrier");
    this.delay = Objects.requireNonNull(delay, "delay");
  }

  @Override
  public synchronized void start() {
    if (thread != null) {
      return;
    }
    thread =
        Executors.newSingleThreadScheduledExecutor(r -> {
          Thread t = new Thread(r, "back-office-follow-up");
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
      retrier.run();
    } catch (RuntimeException ex) {
      LOG.log(
          System.Logger.Level.WARNING,
          "back-office-follow-up run failed: " + ex.getClass().getName());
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
