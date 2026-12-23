package org.jobsite.notification.application.subscriber;

import java.util.Objects;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.jobseekerprofile.contracts.events.OnboardingLevelCompleted;
import org.jobsite.notification.application.command.NotificationDispatcher;
import org.jobsite.notification.domain.model.EventFacts;
import org.jobsite.notification.domain.model.NotificationType;

/** Consumes OnboardingLevelCompleted and dispatches its notification (package section 8.2). */
public final class OnOnboardingLevelCompleted
    implements IntegrationEventHandler<OnboardingLevelCompleted> {

  public static final String NAME = Subscribers.PREFIX + "OnOnboardingLevelCompleted";

  private final NotificationDispatcher dispatcher;

  public OnOnboardingLevelCompleted(NotificationDispatcher dispatcher) {
    this.dispatcher = Objects.requireNonNull(dispatcher, "dispatcher");
  }

  @Override
  public Class<OnboardingLevelCompleted> eventType() {
    return OnboardingLevelCompleted.class;
  }

  @Override
  public String name() {
    return NAME;
  }

  @Override
  public Result<Void> handle(EventEnvelope<OnboardingLevelCompleted> envelope) {
    OnboardingLevelCompleted e = envelope.payload();
    return Subscribers.outcome(
        dispatcher.dispatch(
            NotificationType.ONBOARDING_NUDGE,
            EventFacts.forSeeker(
                e.jobSeekerId(), Subscribers.params("level", String.valueOf(e.level()))),
            envelope.eventId()));
  }
}
