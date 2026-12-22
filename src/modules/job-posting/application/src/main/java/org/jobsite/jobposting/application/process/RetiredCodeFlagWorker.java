package org.jobsite.jobposting.application.process;

import java.util.Objects;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.application.MessageContext;
import org.jobsite.buildingblocks.domain.IdGenerator;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.jobposting.application.JobPostingSettings;
import org.jobsite.jobposting.application.command.FlagRetiredCodesCommand;
import org.jobsite.jobposting.domain.model.RetiredCodeFlagTask;
import org.jobsite.jobposting.domain.repository.RetiredCodeFlagTaskRepository;

/** #36 worker (Q-BC07-P05): one transaction per posting; a failed task stays and is retried. */
public final class RetiredCodeFlagWorker {

  private static final System.Logger LOG = System.getLogger(RetiredCodeFlagWorker.class.getName());

  private final CommandBus commands;
  private final RetiredCodeFlagTaskRepository tasks;
  private final JobPostingSettings settings;
  private final IdGenerator ids;

  public RetiredCodeFlagWorker(
      CommandBus commands,
      RetiredCodeFlagTaskRepository tasks,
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
    for (RetiredCodeFlagTask task : tasks.findBatch(settings.retiredCodeFlagBatch())) {
      try {
        Result<Void> r =
            commands.send(new FlagRetiredCodesCommand(task), MessageContext.system(ids.newUuid(), null));
        if (r.isSuccess()) {
          done++;
        }
      } catch (RuntimeException ex) {
        LOG.log(
            System.Logger.Level.WARNING,
            "retired code flagging failed: jobPostingId={0} error={1}",
            task.jobPostingId().value(),
            ex.getClass().getSimpleName());
      }
    }
    return done;
  }
}
