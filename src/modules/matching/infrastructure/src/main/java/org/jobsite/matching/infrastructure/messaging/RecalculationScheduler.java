package org.jobsite.matching.infrastructure.messaging;

import java.time.Duration;
import java.util.Objects;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import org.jobsite.matching.application.process.RecalculationWorker;
import org.springframework.context.SmartLifecycle;

/** Runs the recalculation worker on its own daemon thread at a fixed delay (several nodes may). */
public class RecalculationScheduler implements SmartLifecycle {

  private static final System.Logger LOG = System.getLogger(RecalculationScheduler.class.getName());

  private final RecalculationWorker worker;
  private final Duration delay;
  private ScheduledExecutorService thread;

  public RecalculationScheduler(RecalculationWorker worker, Duration delay) {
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
          Thread t = new Thread(r, "matching-recalculation");
          t.setDaemon(true);
          return t;
        });
    var unused =
        thread.scheduleWithFixedDelay(
            this::runOnce, delay.toMillis(), delay.toMillis(), TimeUnit.MILLISECONDS);
  }

  /** One run until the queue is idle; an exception never cancels the schedule. */
  public void runOnce() {
    try {
      worker.runUntilIdle();
    } catch (RuntimeException ex) {
      LOG.log(System.Logger.Level.WARNING, "recalculation run failed: " + ex.getClass().getName());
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
