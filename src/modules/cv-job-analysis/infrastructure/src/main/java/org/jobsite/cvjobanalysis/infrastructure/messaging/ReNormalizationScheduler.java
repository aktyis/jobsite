package org.jobsite.cvjobanalysis.infrastructure.messaging;

import java.time.Duration;
import java.util.Objects;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import org.jobsite.cvjobanalysis.application.process.ReNormalizationWorker;
import org.springframework.context.SmartLifecycle;

/** Runs the re-normalization worker on its own daemon thread at a fixed delay. */
public class ReNormalizationScheduler implements SmartLifecycle {

  private static final System.Logger LOG =
      System.getLogger(ReNormalizationScheduler.class.getName());

  private final ReNormalizationWorker worker;
  private final Duration delay;
  private ScheduledExecutorService thread;

  public ReNormalizationScheduler(ReNormalizationWorker worker, Duration delay) {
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
          Thread t = new Thread(r, "cv-job-analysis-renormalization");
          t.setDaemon(true);
          return t;
        });
    var unused =
        thread.scheduleWithFixedDelay(
            this::runOnce, delay.toMillis(), delay.toMillis(), TimeUnit.MILLISECONDS);
  }

  /** One run; an exception never cancels the schedule. */
  public void runOnce() {
    try {
      worker.processNext();
    } catch (RuntimeException ex) {
      LOG.log(
          System.Logger.Level.WARNING, "re-normalization run failed: " + ex.getClass().getName());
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
