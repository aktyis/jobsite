package org.jobsite.activitytracking.application.subscriber;

import org.jobsite.activitytracking.application.command.TrackActivityService;
import org.jobsite.activitytracking.domain.model.SourceActivity;
import org.jobsite.jobseekerprofile.contracts.events.OnboardingLevelCompleted;

/** Records {@code OnboardingLevelCompleted} as an activity (package §5.4). */
public final class OnOnboardingLevelCompleted extends TrackingSubscriber<OnboardingLevelCompleted> {

  public OnOnboardingLevelCompleted(TrackActivityService service) {
    super(OnboardingLevelCompleted.class, "OnOnboardingLevelCompleted", service);
  }

  @Override
  protected SourceActivity translate(OnboardingLevelCompleted e) {
    return new SourceActivity.OnboardingLevelCompleted(e.jobSeekerId(), e.level());
  }
}
