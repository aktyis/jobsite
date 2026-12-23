package org.jobsite.applicationtracking.application.command;

import java.util.Objects;
import org.jobsite.applicationtracking.domain.model.PendingJobClosure;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;

/** #26 and #28: one work item per job (upsert, so a redelivery changes nothing). */
public final class RegisterJobClosureHandler implements CommandHandler<RegisterJobClosure, Void> {

  private final CommandDependencies d;

  public RegisterJobClosureHandler(CommandDependencies deps) {
    this.d = Objects.requireNonNull(deps, "deps");
  }

  @Override
  public Class<RegisterJobClosure> commandType() {
    return RegisterJobClosure.class;
  }

  @Override
  public Result<Void> handle(RegisterJobClosure command) {
    d.closures()
        .upsert(
            new PendingJobClosure(command.jobPostingId(), command.reason(), command.requestedAt()));
    return Result.success();
  }
}
