package org.jobsite.employer.application.process;

import java.time.Clock;
import java.util.List;
import java.util.Objects;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.application.MessageContext;
import org.jobsite.buildingblocks.domain.IdGenerator;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.employer.application.command.ClaimAutoCheckBatchCommand;
import org.jobsite.employer.application.command.ClaimedAutoCheck;
import org.jobsite.employer.application.command.RecordAutoCheckResultCommand;
import org.jobsite.employer.application.command.SyncEmployerVerificationStatusCommand;
import org.jobsite.employer.domain.model.RegistryCheckResult;
import org.jobsite.employer.domain.service.AutomaticVerificationService;

/**
 * The automatic check (Saga §3.2 steps 2-4, Q-BC05-P03): claim (own transaction) → registry checks
 * outside any transaction with the timeout → record (own transaction) → sync the employer (own
 * transaction). A failure leaves the request for the next run after the lease.
 */
public final class VerificationAutoCheckWorker {

  private static final System.Logger LOG =
      System.getLogger(VerificationAutoCheckWorker.class.getName());

  private final CommandBus commands;
  private final AutomaticVerificationService service;
  private final IdGenerator ids;
  private final Clock clock;

  public VerificationAutoCheckWorker(
      CommandBus commands, AutomaticVerificationService service, IdGenerator ids, Clock clock) {
    this.commands = Objects.requireNonNull(commands, "commands");
    this.service = Objects.requireNonNull(service, "service");
    this.ids = Objects.requireNonNull(ids, "ids");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  /** One batch; returns the number of requests whose result was recorded. */
  public int runOnce() {
    Result<List<ClaimedAutoCheck>> claimed =
        commands.send(new ClaimAutoCheckBatchCommand(), context());
    if (claimed.isFailure()) {
      LOG.log(System.Logger.Level.INFO, "auto-check claim failed ({0})", claimed.error().code());
      return 0;
    }
    int recorded = 0;
    for (ClaimedAutoCheck c : claimed.value()) {
      if (!clock.instant().isBefore(c.leaseUntil())) {
        // A slow batch outlived the lease: another run may hold it now (review S2).
        LOG.log(
            System.Logger.Level.INFO,
            "auto-check of request {0} skipped: lease expired",
            c.requestId().value());
        continue;
      }
      try {
        RegistryCheckResult result = service.check(c.companyIdentity(), c.mobile());
        Result<?> r =
            commands.send(new RecordAutoCheckResultCommand(c.requestId(), result), context());
        if (r.isFailure()) {
          LOG.log(
              System.Logger.Level.INFO,
              "auto-check of request {0} not recorded ({1})",
              c.requestId(),
              r.error().code());
          continue;
        }
        recorded++;
        commands.send(new SyncEmployerVerificationStatusCommand(c.employerId()), context());
      } catch (RuntimeException ex) {
        LOG.log(
            System.Logger.Level.INFO,
            "auto-check of request {0} failed ({1}); retried after the lease",
            c.requestId(),
            ex.getClass().getSimpleName());
      }
    }
    return recorded;
  }

  private MessageContext context() {
    return MessageContext.system(ids.newUuid(), null);
  }
}
