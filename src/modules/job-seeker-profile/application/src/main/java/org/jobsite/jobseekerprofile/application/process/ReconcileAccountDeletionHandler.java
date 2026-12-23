package org.jobsite.jobseekerprofile.application.process;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.application.EventPublisher;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.jobseekerprofile.contracts.events.AccountDeletionRequested;
import org.jobsite.jobseekerprofile.domain.model.deletion.AccountDeletion;
import org.jobsite.jobseekerprofile.domain.model.deletion.AccountDeletionState;
import org.jobsite.jobseekerprofile.domain.model.deletion.AccountDeletionTimeoutPolicy;
import org.jobsite.jobseekerprofile.domain.repository.AccountDeletionRepository;

/**
 * STALLED after the ack timeout, re-publish of #8 at most every retry interval, one escalation at
 * requestedAt + escalateAfter (SAGA-AD-3, Q-BC04-PL-02/04). Logs carry ids only, never personal
 * data.
 */
public final class ReconcileAccountDeletionHandler
    implements CommandHandler<ReconcileAccountDeletionCommand, ReconcileOutcome> {

  private final AccountDeletionRepository deletions;
  private final AccountDeletionTimeoutPolicy policy;
  private final EventPublisher events;
  private final Clock clock;

  public ReconcileAccountDeletionHandler(
      AccountDeletionRepository deletions,
      AccountDeletionTimeoutPolicy policy,
      EventPublisher events,
      Clock clock) {
    this.deletions = deletions;
    this.policy = policy;
    this.events = events;
    this.clock = clock;
  }

  @Override
  public Class<ReconcileAccountDeletionCommand> commandType() {
    return ReconcileAccountDeletionCommand.class;
  }

  /**
   * Stall, re-publish and escalate under the row lock. No log line and no metric here: the
   * reconciler emits them from the returned outcome once this transaction has committed.
   */
  @Override
  public Result<ReconcileOutcome> handle(ReconcileAccountDeletionCommand c) {
    Optional<AccountDeletion> found = deletions.findByIdForUpdate(c.jobSeekerId());
    if (found.isEmpty() || found.get().state() == AccountDeletionState.COMPLETED) {
      return Result.success(ReconcileOutcome.none());
    }
    AccountDeletion p = found.get();
    Instant now = clock.instant();
    boolean stalled = p.stallIfOverdue(now);
    boolean republished = false;
    if (p.retryDue(now, policy)) {
      p.recordRetry(now);
      events.publish(new AccountDeletionRequested(p.jobSeekerId(), p.requestedAt()));
      republished = true;
    }
    boolean escalated = p.escalateIfDue(now, policy);
    ReconcileOutcome outcome =
        new ReconcileOutcome(
            stalled,
            republished,
            escalated,
            p.retryCount(),
            p.deadlineAt(),
            p.legalDeadlineAt(policy),
            p.missingContexts());
    if (outcome.changed()) {
      deletions.save(p);
    }
    return Result.success(outcome);
  }
}
