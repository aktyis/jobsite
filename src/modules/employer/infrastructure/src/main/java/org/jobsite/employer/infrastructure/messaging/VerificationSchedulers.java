package org.jobsite.employer.infrastructure.messaging;

import java.util.Objects;
import org.jobsite.employer.application.process.VerificationAutoCheckWorker;
import org.jobsite.employer.application.process.VerificationStatusReconciler;
import org.springframework.scheduling.annotation.Scheduled;

/** Triggers of the automatic check worker and the reconciler (SAGA-EV-2, SAGA-EV-4). */
public class VerificationSchedulers {

  private static final System.Logger LOG = System.getLogger(VerificationSchedulers.class.getName());

  private final VerificationAutoCheckWorker worker;
  private final VerificationStatusReconciler reconciler;

  public VerificationSchedulers(
      VerificationAutoCheckWorker worker, VerificationStatusReconciler reconciler) {
    this.worker = Objects.requireNonNull(worker, "worker");
    this.reconciler = Objects.requireNonNull(reconciler, "reconciler");
  }

  @Scheduled(
      fixedDelayString = "${jobsite.employer.verification.auto-check-delay:PT30S}",
      initialDelayString = "${jobsite.employer.verification.auto-check-delay:PT30S}")
  public void autoCheck() {
    try {
      worker.runOnce();
    } catch (RuntimeException ex) {
      LOG.log(System.Logger.Level.WARNING, "auto-check run failed: {0}", ex.getClass().getName());
    }
  }

  @Scheduled(
      fixedDelayString = "${jobsite.employer.verification.reconcile-interval:PT5M}",
      initialDelayString = "${jobsite.employer.verification.reconcile-interval:PT5M}")
  public void reconcile() {
    try {
      reconciler.run();
    } catch (RuntimeException ex) {
      LOG.log(System.Logger.Level.WARNING, "reconciler run failed: {0}", ex.getClass().getName());
    }
  }
}
