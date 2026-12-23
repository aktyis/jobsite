package org.jobsite.employer.application.process;

import java.util.Objects;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.employer.application.command.RequestReverificationCommand;
import org.jobsite.employer.domain.model.VerificationRequestId;

/**
 * Owner-triggered re-verification (Q-BC05-P02): opens the request, then aligns the employer in a
 * second transaction; a lost sync is repaired by the reconciler.
 */
public final class EmployerVerificationProcess {

  private final CommandBus commands;

  public EmployerVerificationProcess(CommandBus commands) {
    this.commands = Objects.requireNonNull(commands, "commands");
  }

  public Result<VerificationRequestId> requestReverification(EmployerId employerId, Actor actor) {
    Result<VerificationRequestId> opened =
        commands.send(new RequestReverificationCommand(employerId, actor));
    if (opened.isSuccess()) {
      StatusSync.bestEffort(commands, employerId);
    }
    return opened;
  }
}
