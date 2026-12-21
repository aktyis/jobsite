package org.jobsite.jobseekerprofile.application.command;

import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.jobseekerprofile.domain.model.JobSeekerProfileErrors;

/** Handles {@link FlagRetiredSkillsCommand}. */
public final class FlagRetiredSkillsHandler
    implements CommandHandler<FlagRetiredSkillsCommand, Void> {

  private final Seekers seekers;

  public FlagRetiredSkillsHandler(Seekers seekers) {
    this.seekers = seekers;
  }

  @Override
  public Class<FlagRetiredSkillsCommand> commandType() {
    return FlagRetiredSkillsCommand.class;
  }

  @Override
  public Result<Void> handle(FlagRetiredSkillsCommand c) {
    Result<Void> r =
        seekers.change(
            c.jobSeekerId(),
            s -> {
              s.flagRetiredSkills(c.retiredCodes());
              return Result.success();
            });
    return r.isFailure() && JobSeekerProfileErrors.NOT_FOUND.equals(r.error().code())
        ? Result.success()
        : r;
  }
}
