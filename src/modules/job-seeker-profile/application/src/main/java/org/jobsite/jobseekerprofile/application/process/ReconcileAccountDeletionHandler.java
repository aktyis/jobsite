package org.jobsite.jobseekerprofile.application.process;

import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.application.EventPublisher;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.jobseekerprofile.contracts.events.AccountDeletionRequested;
import org.jobsite.jobseekerprofile.domain.model.deletion.AccountDeletion;
import org.jobsite.jobseekerprofile.domain.model.deletion.AccountDeletionTimeoutPolicy;
import org.jobsite.jobseekerprofile.domain.repository.AccountDeletionRepository;

/**
 * STALLED after the ack timeout, re-publish of #8 at most every retry interval, one escalation at
 * requestedAt + escalateAfter (SAGA-AD-3, Q-BC04-PL-02/04). Logs carry ids only, never personal
 * data.
 */
public final class ReconcileAccountDeletionHandler
    implements CommandHandler<ReconcileAccountDeletionCommand, Void> {

  private static final Logger LOG =
      System.getLogger(ReconcileAccountDeletionHandler.class.getName());

  private final AccountDeletionRepository deletions;
  private final AccountDeletionTimeoutPolicy policy;
  private final DeletionMetrics metrics;
  private final EventPublisher events;
  private final Clock clock;

  public ReconcileAccountDeletionHandler(
      AccountDeletionRepository deletions,
      AccountDeletionTimeoutPolicy policy,
      DeletionMetrics metrics,
      EventPublisher events,
      Clock clock) {
    this.deletions = deletions;
    this.policy = policy;
    this.metrics = metrics;
    this.events = events;
    this.clock = clock;
  }

  @Override
  public Class<ReconcileAccountDeletionCommand> commandType() {
    return ReconcileAccountDeletionCommand.class;
  }

  @Override
  public Result<Void> handle(ReconcileAccountDeletionCommand c) {
    Optional<AccountDeletion> found = deletions.findByIdForUpdate(c.jobSeekerId());
    if (found.isEmpty()) {
      return Result.success();
    }
    AccountDeletion p = found.get();
    Instant now = clock.instant();
    boolean changed = false;
    if (p.stallIfOverdue(now)) {
      changed = true;
      LOG.log(
          Level.WARNING,
          "Account deletion STALLED: jobSeekerId={0} deadlineAt={1} missing={2}",
          p.jobSeekerId().value(),
          p.deadlineAt(),
          p.missingContexts());
    }
    if (p.retryDue(now, policy)) {
      p.recordRetry(now);
      changed = true;
      events.publish(new AccountDeletionRequested(p.jobSeekerId(), p.requestedAt()));
      LOG.log(
          Level.INFO,
          "Account deletion #8 re-published: jobSeekerId={0} retryCount={1}",
          p.jobSeekerId().value(),
          p.retryCount());
    }
    if (p.escalateIfDue(now, policy)) {
      changed = true;
      metrics.recordEscalation();
      LOG.log(
          Level.ERROR,
          "Account deletion ESCALATED: jobSeekerId={0} missing={1} legalDeadlineAt={2}",
          p.jobSeekerId().value(),
          p.missingContexts(),
          p.legalDeadlineAt(policy));
    }
    if (changed) {
      deletions.save(p);
    }
    return Result.success();
  }
}
