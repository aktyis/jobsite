package org.jobsite.partnerintegration.infrastructure.messaging;

import java.time.Duration;
import java.util.Objects;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import org.jobsite.partnerintegration.application.process.ImportRunWorker;
import org.springframework.context.SmartLifecycle;

/**
 * Triggers {@link ImportRunWorker#processNext()} on BC-08's own daemon thread (fixed delay), so a
 * long import never holds Spring's shared scheduling thread. One run per tick; an exception never
 * cancels the schedule.
 */
public class ImportRunScheduler implements SmartLifecycle {

  private static final System.Logger LOG = System.getLogger(ImportRunScheduler.class.getName());

  private final ImportRunWorker worker;
  private final Duration delay;
  private ScheduledExecutorService thread;

  public ImportRunScheduler(ImportRunWorker worker, Duration delay) {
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
          Thread t = new Thread(r, "partner-import-worker");
          t.setDaemon(true);
          return t;
        });
    long millis = delay.toMillis();
    thread.scheduleWithFixedDelay(this::tick, millis, millis, TimeUnit.MILLISECONDS);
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

  /** One worker tick; never lets an exception cancel the schedule. */
  public void tick() {
    try {
      worker.processNext();
    } catch (RuntimeException ex) {
      LOG.log(System.Logger.Level.ERROR, "import worker tick failed: " + ex.getClass().getName());
    }
  }
}
