package org.jobsite.jobposting.application.process;

import java.util.List;
import java.util.Objects;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.application.MessageContext;
import org.jobsite.buildingblocks.domain.IdGenerator;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.jobposting.application.JobPostingSettings;
import org.jobsite.jobposting.application.command.PauseForEmployerDeactivationCommand;
import org.jobsite.jobposting.domain.repository.EmployerPauseTaskRepository;

/**
 * SAGA-DC-1 worker: one top-level command, hence one transaction, per pending task. A failure is
 * counted outside that transaction; the task stays PENDING and is retried (R-SAGA-3). One WARN
 * with ids only when a task fails for the third time.
 */
public final class EmployerPostingPauseWorker {

  static final int WARN_AT_ATTEMPT = 3;
  private static final System.Logger LOG =
      System.getLogger(EmployerPostingPauseWorker.class.getName());

  private final CommandBus commands;
  private final EmployerPauseTaskRepository tasks;
  private final JobPostingSettings settings;
  private final IdGenerator ids;

  public EmployerPostingPauseWorker(
      CommandBus commands,
      EmployerPauseTaskRepository tasks,
      JobPostingSettings settings,
      IdGenerator ids) {
    this.commands = Objects.requireNonNull(commands, "commands");
    this.tasks = Objects.requireNonNull(tasks, "tasks");
    this.settings = Objects.requireNonNull(settings, "settings");
    this.ids = Objects.requireNonNull(ids, "ids");
  }

  /** One batch; returns the number of tasks processed successfully. */
  public int runOnce() {
    int done = 0;
    List<JobPostingId> pending = tasks.findPending(settings.pauseBatch());
    for (JobPostingId id : pending) {
      boolean ok;
      try {
        Result<Void> r =
            commands.send(
                new PauseForEmployerDeactivationCommand(id),
                MessageContext.system(ids.newUuid(), null));
        ok = r.isSuccess();
      } catch (RuntimeException ex) {
        ok = false;
      }
      if (ok) {
        done++;
      } else {
        int attempts = tasks.recordFailure(id);
        if (attempts == WARN_AT_ATTEMPT) {
          LOG.log(
              System.Logger.Level.WARNING,
              "employer pause task keeps failing: jobPostingId={0} attempts={1}",
              id.value(),
              attempts);
        }
      }
    }
    return done;
  }
}
