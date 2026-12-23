package org.jobsite.applicationtracking.application.command;

import java.util.Objects;
import java.util.Optional;
import org.jobsite.applicationtracking.domain.model.Application;
import org.jobsite.applicationtracking.domain.model.ApplicationTrackingErrors;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;

/**
 * INV-BC13-10: the system closes one application (also a purged or hidden one). #41 is published
 * only when the status changed, with a null seeker for a purged application.
 */
public final class CloseApplicationHandler implements CommandHandler<CloseApplication, Void> {

  private final CommandDependencies d;

  public CloseApplicationHandler(CommandDependencies deps) {
    this.d = Objects.requireNonNull(deps, "deps");
  }

  @Override
  public Class<CloseApplication> commandType() {
    return CloseApplication.class;
  }

  @Override
  public Result<Void> handle(CloseApplication command) {
    Optional<Application> found = d.applications().findById(command.applicationId());
    if (found.isEmpty()) {
      return Result.failure(ApplicationTrackingErrors.notFound());
    }
    Application application = found.get();
    Result<Void> closed = application.close(command.reason(), d.clock().instant());
    if (closed.isFailure()) {
      return closed;
    }
    if (!application.domainEvents().isEmpty()) {
      d.applications().save(application);
      ApplicationEvents.publish(d.events(), application);
    }
    return Result.success();
  }
}
