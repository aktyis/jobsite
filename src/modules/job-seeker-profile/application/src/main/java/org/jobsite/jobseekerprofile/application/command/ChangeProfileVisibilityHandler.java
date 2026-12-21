package org.jobsite.jobseekerprofile.application.command;

import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.application.EventPublisher;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.jobseekerprofile.contracts.events.ProfileVisibilityChanged;
import org.jobsite.jobseekerprofile.domain.model.JobSeekerProfileErrors;

/** Handles {@link ChangeProfileVisibilityCommand}. */
public final class ChangeProfileVisibilityHandler
    implements CommandHandler<ChangeProfileVisibilityCommand, Void> {

  private final Seekers seekers;
  private final EventPublisher events;

  public ChangeProfileVisibilityHandler(Seekers seekers, EventPublisher events) {
    this.seekers = seekers;
    this.events = events;
  }

  @Override
  public Class<ChangeProfileVisibilityCommand> commandType() {
    return ChangeProfileVisibilityCommand.class;
  }

  @Override
  public Result<Void> handle(ChangeProfileVisibilityCommand c) {
    if (c.visibility() == null) {
      return Result.failure(JobSeekerProfileErrors.fieldInvalid());
    }
    Result<Boolean> r = seekers.change(c.jobSeekerId(), s -> s.changeVisibility(c.visibility()));
    if (r.isFailure()) {
      return Result.failure(r.error());
    }
    if (r.value()) {
      events.publish(new ProfileVisibilityChanged(c.jobSeekerId(), c.visibility().name()));
    }
    return Result.success();
  }
}
