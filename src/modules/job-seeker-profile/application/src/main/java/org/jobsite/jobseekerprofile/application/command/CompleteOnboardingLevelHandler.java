package org.jobsite.jobseekerprofile.application.command;

import java.util.List;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.application.EventPublisher;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.jobseekerprofile.contracts.events.OnboardingLevelCompleted;
import org.jobsite.jobseekerprofile.contracts.events.ProfileUpdated;
import org.jobsite.jobseekerprofile.domain.model.JobSeekerProfileErrors;

/** Handles {@link CompleteOnboardingLevelCommand}. */
public final class CompleteOnboardingLevelHandler
    implements CommandHandler<CompleteOnboardingLevelCommand, Void> {

  private final Seekers seekers;
  private final EventPublisher events;

  public CompleteOnboardingLevelHandler(Seekers seekers, EventPublisher events) {
    this.seekers = seekers;
    this.events = events;
  }

  @Override
  public Class<CompleteOnboardingLevelCommand> commandType() {
    return CompleteOnboardingLevelCommand.class;
  }

  @Override
  public Result<Void> handle(CompleteOnboardingLevelCommand c) {
    if (c.level() == null) {
      return Result.failure(JobSeekerProfileErrors.fieldInvalid());
    }
    Result<Void> r = seekers.change(c.jobSeekerId(), s -> s.completeLevel(c.level()));
    if (r.isSuccess()) {
      events.publish(new OnboardingLevelCompleted(c.jobSeekerId(), c.level().number()));
      events.publish(new ProfileUpdated(c.jobSeekerId(), List.of("ONBOARDING_LEVEL")));
    }
    return r;
  }
}
