package org.jobsite.applicationtracking.infrastructure.messaging;

import java.time.Duration;
import java.util.Objects;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import org.jobsite.applicationtracking.application.process.ApplicationClosureWorker;
import org.springframework.context.SmartLifecycle;

/** Runs the closure worker on its own daemon thread at a fixed delay (several nodes may). */
public class ApplicationClosureScheduler implements SmartLifecycle {

  private static final System.Logger LOG =
      System.getLogger(ApplicationClosureScheduler.class.getName());

  private final ApplicationClosureWorker worker;
  private final Duration delay;
  private ScheduledExecutorService thread;

  public ApplicationClosureScheduler(ApplicationClosureWorker worker, Duration delay) {
    this.worker = Objects.requireNonNull(worker, "worker");
    this.delay = Objects.requireNonNull(delay, "delay");
  }

  @Override
  public synchronized void start() {
    if (thread != null) {
      return;
    }
    thread =
        Executors.newSingleThreadScheduledExecutor(r -> {
          Thread t = new Thread(r, "application-tracking-closure");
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
      worker.runOnce();
    } catch (RuntimeException ex) {
      LOG.log(System.Logger.Level.WARNING, "closure run failed: " + ex.getClass().getName());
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
