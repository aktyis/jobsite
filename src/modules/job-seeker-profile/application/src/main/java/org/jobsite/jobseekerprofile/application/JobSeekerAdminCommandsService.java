package org.jobsite.jobseekerprofile.application;

import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.AdminId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.jobseekerprofile.application.command.DeactivateJobSeekerCommand;
import org.jobsite.jobseekerprofile.application.command.ReactivateJobSeekerCommand;
import org.jobsite.jobseekerprofile.contracts.api.JobSeekerAdminCommands;

/** {@link JobSeekerAdminCommands} over the command bus. */
final class JobSeekerAdminCommandsService implements JobSeekerAdminCommands {

  private final CommandBus commands;

  JobSeekerAdminCommandsService(CommandBus commands) {
    this.commands = commands;
  }

  @Override
  public Result<Void> deactivate(JobSeekerId jobSeekerId, String reason, AdminId adminId) {
    return commands.send(new DeactivateJobSeekerCommand(jobSeekerId, reason, true, true));
  }

  @Override
  public Result<Void> reactivate(JobSeekerId jobSeekerId, AdminId adminId) {
    return commands.send(new ReactivateJobSeekerCommand(jobSeekerId, true));
  }
}
