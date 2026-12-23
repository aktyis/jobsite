package org.jobsite.applicationtracking.application.command;

import java.util.Objects;
import java.util.Optional;
import org.jobsite.applicationtracking.domain.model.Application;
import org.jobsite.applicationtracking.domain.model.ApplicationTrackingErrors;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;

/** INV-BC13-05, 07, 09: an employer member moves an application; HIRED also publishes #42. */
public final class ChangeApplicationStatusHandler
    implements CommandHandler<ChangeApplicationStatus, Void> {

  private final CommandDependencies d;
  private final EmployerAccess access;

  public ChangeApplicationStatusHandler(CommandDependencies deps) {
    this.d = Objects.requireNonNull(deps, "deps");
    this.access = new EmployerAccess(deps.memberships(), deps.visibility());
  }

  @Override
  public Class<ChangeApplicationStatus> commandType() {
    return ChangeApplicationStatus.class;
  }

  @Override
  public Result<Void> handle(ChangeApplicationStatus command) {
    Optional<Application> found = d.applications().findById(command.applicationId());
    if (found.isEmpty()) {
      return Result.failure(ApplicationTrackingErrors.notFound());
    }
    Application application = found.get();
    Result<EmployerId> employer = access.authorize(command.actor(), application);
    if (employer.isFailure()) {
      return Result.failure(employer.error());
    }
    Result<Void> moved =
        application.moveTo(
            command.target(),
            employer.value(),
            command.actor().userAccountId(),
            d.clock().instant());
    if (moved.isFailure()) {
      return moved;
    }
    d.applications().save(application);
    ApplicationEvents.publish(d.events(), application);
    return Result.success();
  }
}
