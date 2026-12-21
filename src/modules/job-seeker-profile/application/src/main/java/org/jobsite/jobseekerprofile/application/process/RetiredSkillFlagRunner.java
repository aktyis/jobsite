package org.jobsite.jobseekerprofile.application.process;

import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.util.List;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.jobseekerprofile.application.command.FlagRetiredSkillsCommand;
import org.jobsite.jobseekerprofile.domain.model.RetiredSkillTask;
import org.jobsite.jobseekerprofile.domain.repository.RetiredSkillTaskRepository;

/** Works off retired-skill tasks: one FlagRetiredSkills per seeker (Q-BC04-PL-03). */
public final class RetiredSkillFlagRunner {

  private static final Logger LOG = System.getLogger(RetiredSkillFlagRunner.class.getName());
  private static final int BATCH = 50;

  private final RetiredSkillTaskRepository tasks;
  private final CommandBus bus;

  public RetiredSkillFlagRunner(RetiredSkillTaskRepository tasks, CommandBus bus) {
    this.tasks = tasks;
    this.bus = bus;
  }

  /** Runs until no task is left or a whole batch failed. */
  public void run() {
    while (true) {
      List<RetiredSkillTask> batch = tasks.findBatch(BATCH);
      if (batch.isEmpty()) {
        return;
      }
      int done = 0;
      for (RetiredSkillTask t : batch) {
        Result<Void> r = bus.send(new FlagRetiredSkillsCommand(t.jobSeekerId(), t.skillCodes()));
        if (r.isSuccess()) {
          tasks.delete(t.jobSeekerId(), t.taxonomyVersion());
          done++;
        } else {
          LOG.log(
              Level.WARNING,
              "Retired-skill flagging failed: jobSeekerId={0} code={1}",
              t.jobSeekerId().value(),
              r.error().code());
        }
      }
      if (done == 0) {
        return;
      }
    }
  }
}
