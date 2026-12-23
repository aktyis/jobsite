package org.jobsite.applicationtracking.application.command;

import java.util.Objects;
import java.util.Optional;
import org.jobsite.applicationtracking.domain.model.Application;
import org.jobsite.applicationtracking.domain.model.ApplicationTrackingErrors;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/** INV-BC13-06: only the applicant withdraws, from SUBMITTED or VIEWED. */
public final class WithdrawApplicationHandler implements CommandHandler<WithdrawApplication, Void> {

  private final CommandDependencies d;

  public WithdrawApplicationHandler(CommandDependencies deps) {
    this.d = Objects.requireNonNull(deps, "deps");
  }

  @Override
  public Class<WithdrawApplication> commandType() {
    return WithdrawApplication.class;
  }

  @Override
  public Result<Void> handle(WithdrawApplication command) {
    Optional<Application> found = d.applications().findById(command.applicationId());
    if (found.isEmpty()) {
      return Result.failure(ApplicationTrackingErrors.notFound());
    }
    Application application = found.get();
    JobSeekerId seeker = JobSeekerId.forUserAccount(command.actor().userAccountId());
    Result<Void> withdrawn =
        application.withdraw(seeker, command.actor().userAccountId(), d.clock().instant());
    if (withdrawn.isFailure()) {
      return withdrawn;
    }
    d.applications().save(application);
    ApplicationEvents.publish(d.events(), application);
    return Result.success();
  }
}
