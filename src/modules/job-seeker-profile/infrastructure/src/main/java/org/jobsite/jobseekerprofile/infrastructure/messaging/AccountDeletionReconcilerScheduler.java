package org.jobsite.jobseekerprofile.infrastructure.messaging;

import java.util.Objects;
import org.jobsite.jobseekerprofile.application.process.AccountDeletionReconciler;
import org.springframework.scheduling.annotation.Scheduled;

/** Runs the AccountDeletion reconciler (SAGA-AD-3; Q-BC04-PL-16): every 15 minutes by default. */
public class AccountDeletionReconcilerScheduler {

  private final AccountDeletionReconciler reconciler;

  public AccountDeletionReconcilerScheduler(AccountDeletionReconciler reconciler) {
    this.reconciler = Objects.requireNonNull(reconciler, "reconciler");
  }

  @Scheduled(
      fixedDelayString = "${jobsite.jobseeker.deletion.reconcile-interval:PT15M}",
      initialDelayString = "${jobsite.jobseeker.deletion.reconcile-interval:PT15M}")
  public void run() {
    reconciler.run();
  }
}
