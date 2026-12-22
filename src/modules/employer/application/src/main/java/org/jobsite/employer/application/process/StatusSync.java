package org.jobsite.employer.application.process;

import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.employer.application.command.SyncEmployerVerificationStatusCommand;

/**
 * The best-effort status sync after a verification change (SAGA-EV-3). A failure never fails the
 * caller, whose change is already committed; the reconciler repairs it (SAGA-EV-4). It is logged
 * with the employer id and the error code or exception class only, no PII (review S8 / S-3).
 */
public final class StatusSync {

  private static final System.Logger LOG = System.getLogger(StatusSync.class.getName());

  private StatusSync() {}

  /** Sends the sync; logs a failure result or exception at INFO. */
  public static void bestEffort(CommandBus commands, EmployerId employerId) {
    bestEffort(commands, employerId, LOG);
  }

  static void bestEffort(CommandBus commands, EmployerId employerId, System.Logger log) {
    try {
      Result<Void> r = commands.send(new SyncEmployerVerificationStatusCommand(employerId));
      if (r.isFailure()) {
        log.log(
            System.Logger.Level.INFO,
            "verification status sync of employer {0} failed: {1}; the reconciler repairs it",
            employerId.value(),
            r.error().code());
      }
    } catch (RuntimeException ex) {
      log.log(
          System.Logger.Level.INFO,
          "verification status sync of employer {0} failed: {1}; the reconciler repairs it",
          employerId.value(),
          ex.getClass().getName());
    }
  }
}
