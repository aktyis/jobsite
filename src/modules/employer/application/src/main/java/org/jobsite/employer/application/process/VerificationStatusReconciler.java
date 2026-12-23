package org.jobsite.employer.application.process;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.application.MessageContext;
import org.jobsite.buildingblocks.application.QueryBus;
import org.jobsite.buildingblocks.domain.IdGenerator;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.employer.application.command.SyncEmployerVerificationStatusCommand;
import org.jobsite.employer.application.query.FindMisalignedEmployersQuery;

/**
 * SAGA-EV-4: re-runs the sync for employers whose status does not follow their latest request. Per
 * failure INFO; exactly one WARN naming the employer at the third consecutive failure (Q-BC05-P17).
 */
public final class VerificationStatusReconciler {

  static final int WARN_AFTER = 3;
  static final int BATCH = 100;

  private static final System.Logger DEFAULT_LOG =
      System.getLogger(VerificationStatusReconciler.class.getName());

  private final CommandBus commands;
  private final QueryBus queries;
  private final IdGenerator ids;
  private final System.Logger log;
  private final Map<EmployerId, Integer> failures = new HashMap<>();

  /** Consecutive failures per candidate (unit tests). */
  int failureCount(EmployerId id) {
    return failures.getOrDefault(id, 0);
  }

  public VerificationStatusReconciler(CommandBus commands, QueryBus queries, IdGenerator ids) {
    this(commands, queries, ids, DEFAULT_LOG);
  }

  /** With an explicit logger (unit tests). */
  VerificationStatusReconciler(
      CommandBus commands, QueryBus queries, IdGenerator ids, System.Logger log) {
    this.commands = Objects.requireNonNull(commands, "commands");
    this.queries = Objects.requireNonNull(queries, "queries");
    this.ids = Objects.requireNonNull(ids, "ids");
    this.log = Objects.requireNonNull(log, "log");
  }

  /** One pass over the candidates. */
  public synchronized void run() {
    Result<List<EmployerId>> candidates = queries.ask(new FindMisalignedEmployersQuery(BATCH));
    if (candidates.isFailure()) {
      log.log(
          System.Logger.Level.INFO,
          "reconciler: candidates not read ({0})",
          candidates.error().code());
      return;
    }
    // An employer that is no longer a candidate was repaired elsewhere (review N1).
    failures.keySet().retainAll(new java.util.HashSet<>(candidates.value()));
    for (EmployerId id : candidates.value()) {
      String reason;
      try {
        Result<Void> r =
            commands.send(
                new SyncEmployerVerificationStatusCommand(id),
                MessageContext.system(ids.newUuid(), null));
        if (r.isSuccess()) {
          failures.remove(id);
          continue;
        }
        reason = r.error().code();
      } catch (RuntimeException ex) {
        reason = ex.getClass().getSimpleName();
      }
      failed(id, reason);
    }
  }

  private void failed(EmployerId id, String reason) {
    int n = failures.merge(id, 1, Integer::sum);
    if (n == WARN_AFTER) {
      log.log(
          System.Logger.Level.WARNING,
          "reconciler: sync of employer {0} failed {1} times in a row ({2})",
          id.value(),
          n,
          reason);
    } else {
      log.log(
          System.Logger.Level.INFO,
          "reconciler: sync of employer {0} failed ({1})",
          id.value(),
          reason);
    }
  }
}
