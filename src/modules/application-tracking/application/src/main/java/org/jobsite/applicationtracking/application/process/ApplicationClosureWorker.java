package org.jobsite.applicationtracking.application.process;

import java.util.List;
import java.util.Objects;
import org.jobsite.applicationtracking.application.command.CloseApplication;
import org.jobsite.applicationtracking.domain.model.ApplicationId;
import org.jobsite.applicationtracking.domain.model.PendingJobClosure;
import org.jobsite.applicationtracking.domain.repository.ApplicationReadRepository;
import org.jobsite.applicationtracking.domain.repository.PendingJobClosureRepository;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.application.MessageContext;
import org.jobsite.buildingblocks.domain.IdGenerator;
import org.jobsite.buildingblocks.domain.Result;

/**
 * Closes the open applications of every pending job, one application per transaction (TD section 2
 * rule 2): a batch of open ids per tick, a {@link CloseApplication} per id, and the work item is
 * deleted once no open application is left. A failing application is logged (code and ids) and the
 * item stays for the next tick. Several nodes may run it: closing is idempotent and an application
 * touched by two nodes at once loses one of them to the version check.
 */
public final class ApplicationClosureWorker {

  private static final System.Logger LOG =
      System.getLogger(ApplicationClosureWorker.class.getName());

  private final CommandBus commands;
  private final PendingJobClosureRepository closures;
  private final ApplicationReadRepository reads;
  private final IdGenerator ids;
  private final int batch;

  public ApplicationClosureWorker(
      CommandBus commands,
      PendingJobClosureRepository closures,
      ApplicationReadRepository reads,
      IdGenerator ids,
      int batch) {
    this.commands = Objects.requireNonNull(commands, "commands");
    this.closures = Objects.requireNonNull(closures, "closures");
    this.reads = Objects.requireNonNull(reads, "reads");
    this.ids = Objects.requireNonNull(ids, "ids");
    if (batch < 1) {
      throw new IllegalArgumentException("batch must be >= 1, was " + batch);
    }
    this.batch = batch;
  }

  /** One tick over every pending job; an exception of one job never stops the others. */
  public void runOnce() {
    for (PendingJobClosure item : closures.findAll()) {
      try {
        process(item);
      } catch (RuntimeException e) {
        LOG.log(
            System.Logger.Level.WARNING,
            "job closure failed: jobPostingId="
                + item.jobPostingId().value()
                + " error="
                + e.getClass().getSimpleName());
      }
    }
  }

  private void process(PendingJobClosure item) {
    List<ApplicationId> open = reads.findOpenIdsByJob(item.jobPostingId(), batch);
    if (open.isEmpty()) {
      closures.delete(item.jobPostingId());
      return;
    }
    for (ApplicationId id : open) {
      close(item, id);
    }
  }

  private void close(PendingJobClosure item, ApplicationId id) {
    try {
      Result<Void> result =
          commands.send(
              new CloseApplication(id, item.reason()), MessageContext.system(ids.newUuid(), null));
      if (result.isFailure()) {
        LOG.log(
            System.Logger.Level.ERROR,
            "application not closed: applicationId="
                + id.value()
                + " jobPostingId="
                + item.jobPostingId().value()
                + " code="
                + result.error().code());
      }
    } catch (RuntimeException e) {
      LOG.log(
          isLostRace(e) ? System.Logger.Level.DEBUG : System.Logger.Level.WARNING,
          "application closure retried later: applicationId="
              + id.value()
              + " error="
              + e.getClass().getSimpleName());
    }
  }

  /** Another node won the version check: normal with several nodes, not worth a warning. */
  static boolean isLostRace(Throwable e) {
    for (Class<?> c = e.getClass(); c != null; c = c.getSuperclass()) {
      if (c.getSimpleName().equals("OptimisticLockingFailureException")) {
        return true;
      }
    }
    return false;
  }
}
