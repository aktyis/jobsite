package org.jobsite.jobseekerprofile.application.process;

import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.BiFunction;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.application.MessageContext;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.jobseekerprofile.application.command.MarkJobSeekerDeletedCommand;
import org.jobsite.jobseekerprofile.domain.model.AccountStatus;
import org.jobsite.jobseekerprofile.domain.model.JobSeeker;
import org.jobsite.jobseekerprofile.domain.model.deletion.AccountDeletionRef;
import org.jobsite.jobseekerprofile.domain.model.deletion.AccountDeletionState;
import org.jobsite.jobseekerprofile.domain.repository.AccountDeletionRepository;
import org.jobsite.jobseekerprofile.domain.repository.JobSeekerRepository;

/**
 * The scheduled AccountDeletion reconciler (SAGA-AD-3, plan S8).
 *
 * <ol>
 *   <li>Snapshots the ids of the open processes first (keyset on {@code jobSeekerId}), so a process
 *       that completes during the run cannot shift a page (code review S5).
 *   <li>Sends one top-level reconcile command per open process under the origin #8 context
 *       (Q-BC04-PL-04). The STALLED / re-publish / ESCALATED log lines and the escalation metric
 *       are emitted from the returned outcome, i.e. after that command committed (code review S4).
 *   <li>Runs the MarkJobSeekerDeleted backstop only for COMPLETED processes whose seeker is still
 *       DELETION_REQUESTED (code review S1).
 *   <li>Sets the STALLED gauge.
 * </ol>
 *
 * A failure of one process never stops the run.
 */
public final class AccountDeletionReconciler {

  private static final Logger LOG = System.getLogger(AccountDeletionReconciler.class.getName());
  static final int PAGE = 100;

  private final AccountDeletionRepository deletions;
  private final JobSeekerRepository seekers;
  private final DeletionMetrics metrics;
  private final CommandBus bus;

  public AccountDeletionReconciler(
      AccountDeletionRepository deletions,
      JobSeekerRepository seekers,
      DeletionMetrics metrics,
      CommandBus bus) {
    this.deletions = deletions;
    this.seekers = seekers;
    this.metrics = metrics;
    this.bus = bus;
  }

  public void run() {
    for (AccountDeletionRef p : snapshot(deletions::findOpen)) {
      send(new ReconcileAccountDeletionCommand(p.jobSeekerId()), p).ifPresent(o -> signal(p, o));
    }
    for (AccountDeletionRef p : snapshot(deletions::findCompletedAwaitingPurge)) {
      Optional<JobSeeker> seeker = seekers.findById(p.jobSeekerId());
      if (seeker.isPresent() && seeker.get().accountStatus() == AccountStatus.DELETION_REQUESTED) {
        send(new MarkJobSeekerDeletedCommand(p.jobSeekerId()), p);
      }
    }
    metrics.recordStalledProcesses(deletions.count(AccountDeletionState.STALLED));
  }

  /** Called after the reconcile command committed. */
  private void signal(AccountDeletionRef p, ReconcileOutcome o) {
    if (o.stalled()) {
      LOG.log(
          Level.WARNING,
          "Account deletion STALLED: jobSeekerId={0} deadlineAt={1} missing={2}",
          p.jobSeekerId().value(),
          o.deadlineAt(),
          o.missing());
    }
    if (o.republished()) {
      LOG.log(
          Level.INFO,
          "Account deletion #8 re-published: jobSeekerId={0} retryCount={1}",
          p.jobSeekerId().value(),
          o.retryCount());
    }
    if (o.escalated()) {
      metrics.recordEscalation();
      LOG.log(
          Level.ERROR,
          "Account deletion ESCALATED: jobSeekerId={0} missing={1} legalDeadlineAt={2}",
          p.jobSeekerId().value(),
          o.missing(),
          o.legalDeadlineAt());
    }
  }

  private <R> Optional<R> send(Command<R> command, AccountDeletionRef p) {
    MessageContext origin = MessageContext.system(p.originCorrelationId(), p.originEventId());
    try {
      Result<R> r = bus.send(command, origin);
      if (r.isSuccess()) {
        return Optional.ofNullable(r.value());
      }
      LOG.log(
          Level.WARNING,
          "Account deletion reconcile failed: jobSeekerId={0} code={1}",
          p.jobSeekerId().value(),
          r.error().code());
    } catch (RuntimeException e) {
      LOG.log(
          Level.WARNING,
          "Account deletion reconcile failed: jobSeekerId={0} error={1}",
          p.jobSeekerId().value(),
          e.getClass().getSimpleName());
    }
    return Optional.empty();
  }

  /** Every ref of a keyset query, read completely before any command is sent. */
  static List<AccountDeletionRef> snapshot(
      BiFunction<JobSeekerId, Integer, List<AccountDeletionRef>> page) {
    List<AccountDeletionRef> out = new ArrayList<>();
    JobSeekerId after = null;
    while (true) {
      List<AccountDeletionRef> batch = page.apply(after, PAGE);
      out.addAll(batch);
      if (batch.size() < PAGE) {
        return out;
      }
      after = batch.get(batch.size() - 1).jobSeekerId();
    }
  }
}
