package org.jobsite.employer.infrastructure.messaging;

import java.time.Duration;
import java.util.Objects;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.jobsite.employer.application.process.VerificationAutoCheckWorker;
import org.jobsite.employer.application.process.VerificationStatusReconciler;
import org.springframework.context.SmartLifecycle;

/**
 * Triggers of the automatic check worker and the reconciler (SAGA-EV-2, SAGA-EV-4) on BC-05's own
 * two daemon threads, so a slow registry batch never holds Spring's shared scheduling thread that
 * other modules use (review S1). Fixed delay, as {@code @Scheduled(fixedDelay)} would.
 */
public class VerificationSchedulers implements SmartLifecycle {

  private static final System.Logger LOG = System.getLogger(VerificationSchedulers.class.getName());

  private final VerificationAutoCheckWorker worker;
  private final VerificationStatusReconciler reconciler;
  private final Duration autoCheckDelay;
  private final Duration reconcileInterval;
  private ScheduledExecutorService threads;

  public VerificationSchedulers(
      VerificationAutoCheckWorker worker,
      VerificationStatusReconciler reconciler,
      Duration autoCheckDelay,
      Duration reconcileInterval) {
    this.worker = Objects.requireNonNull(worker, "worker");
    this.reconciler = Objects.requireNonNull(reconciler, "reconciler");
    this.autoCheckDelay = Objects.requireNonNull(autoCheckDelay, "autoCheckDelay");
    this.reconcileInterval = Objects.requireNonNull(reconcileInterval, "reconcileInterval");
  }

  @Override
  public synchronized void start() {
    if (threads != null) {
      return;
    }
    AtomicInteger n = new AtomicInteger();
    threads =
        Executors.newScheduledThreadPool(
            2,
            r -> {
              Thread t = new Thread(r, "employer-verification-" + n.incrementAndGet());
              t.setDaemon(true);
              return t;
            });
    long check = autoCheckDelay.toMillis();
    long reconcile = reconcileInterval.toMillis();
    threads.scheduleWithFixedDelay(this::autoCheck, check, check, TimeUnit.MILLISECONDS);
    threads.scheduleWithFixedDelay(this::reconcile, reconcile, reconcile, TimeUnit.MILLISECONDS);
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

  /** One worker run; never lets an exception cancel the schedule. */
  public void autoCheck() {
    try {
      worker.runOnce();
    } catch (RuntimeException ex) {
      LOG.log(System.Logger.Level.WARNING, "auto-check run failed: {0}", ex.getClass().getName());
    }
  }

  /** One reconciler run; never lets an exception cancel the schedule. */
  public void reconcile() {
    try {
      reconciler.run();
    } catch (RuntimeException ex) {
      LOG.log(System.Logger.Level.WARNING, "reconciler run failed: {0}", ex.getClass().getName());
    }
  }
}
