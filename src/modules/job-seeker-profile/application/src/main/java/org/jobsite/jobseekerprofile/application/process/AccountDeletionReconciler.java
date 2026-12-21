package org.jobsite.jobseekerprofile.application.process;

import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.application.MessageContext;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.jobseekerprofile.application.command.MarkJobSeekerDeletedCommand;
import org.jobsite.jobseekerprofile.domain.model.AccountStatus;
import org.jobsite.jobseekerprofile.domain.model.JobSeeker;
import org.jobsite.jobseekerprofile.domain.model.deletion.AccountDeletion;
import org.jobsite.jobseekerprofile.domain.model.deletion.AccountDeletionState;
import org.jobsite.jobseekerprofile.domain.repository.AccountDeletionRepository;
import org.jobsite.jobseekerprofile.domain.repository.JobSeekerRepository;

/**
 * The scheduled AccountDeletion reconciler (SAGA-AD-3, plan S8). One top-level send per process
 * under the origin #8 context (Q-BC04-PL-04), the MarkJobSeekerDeleted backstop for COMPLETED
 * processes, then the STALLED gauge. A failure of one process never stops the run.
 */
public final class AccountDeletionReconciler {

  private static final Logger LOG = System.getLogger(AccountDeletionReconciler.class.getName());
  private static final int PAGE = 100;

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

  /** One reconciler run. */
  public void run() {
    for (AccountDeletion p : all(null)) {
      MessageContext origin = MessageContext.system(p.originCorrelationId(), p.originEventId());
      send(new ReconcileAccountDeletionCommand(p.jobSeekerId()), origin, p);
    }
    for (AccountDeletion p : all(AccountDeletionState.COMPLETED)) {
      Optional<JobSeeker> seeker = seekers.findById(p.jobSeekerId());
      if (seeker.isPresent() && seeker.get().accountStatus() == AccountStatus.DELETION_REQUESTED) {
        MessageContext origin = MessageContext.system(p.originCorrelationId(), p.originEventId());
        send(new MarkJobSeekerDeletedCommand(p.jobSeekerId()), origin, p);
      }
    }
    metrics.recordStalledProcesses(deletions.count(AccountDeletionState.STALLED));
  }

  private void send(
      org.jobsite.buildingblocks.application.Command<Void> command,
      MessageContext context,
      AccountDeletion p) {
    try {
      Result<Void> r = bus.send(command, context);
      if (r.isFailure()) {
        LOG.log(
            Level.WARNING,
            "Account deletion reconcile failed: jobSeekerId={0} code={1}",
            p.jobSeekerId().value(),
            r.error().code());
      }
    } catch (RuntimeException e) {
      LOG.log(
          Level.WARNING,
          "Account deletion reconcile failed: jobSeekerId={0} error={1}",
          p.jobSeekerId().value(),
          e.getClass().getSimpleName());
    }
  }

  private List<AccountDeletion> all(AccountDeletionState state) {
    List<AccountDeletion> out = new ArrayList<>();
    for (int page = 0; ; page++) {
      List<AccountDeletion> batch = deletions.search(state, page, PAGE);
      out.addAll(batch);
      if (batch.size() < PAGE) {
        return out;
      }
    }
  }
}
