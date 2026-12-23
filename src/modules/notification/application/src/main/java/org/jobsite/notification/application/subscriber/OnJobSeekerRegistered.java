package org.jobsite.notification.application.subscriber;

import java.util.Map;
import java.util.Objects;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.jobseekerprofile.contracts.events.JobSeekerRegistered;
import org.jobsite.notification.application.command.NotificationDispatcher;
import org.jobsite.notification.domain.model.EventFacts;
import org.jobsite.notification.domain.model.NotificationType;

/** Consumes JobSeekerRegistered and dispatches its notification (package section 8.2). */
public final class OnJobSeekerRegistered implements IntegrationEventHandler<JobSeekerRegistered> {

  public static final String NAME = Subscribers.PREFIX + "OnJobSeekerRegistered";

  private final NotificationDispatcher dispatcher;

  public OnJobSeekerRegistered(NotificationDispatcher dispatcher) {
    this.dispatcher = Objects.requireNonNull(dispatcher, "dispatcher");
  }

  @Override
  public Class<JobSeekerRegistered> eventType() {
    return JobSeekerRegistered.class;
  }

  @Override
  public String name() {
    return NAME;
  }

  @Override
  public Result<Void> handle(EventEnvelope<JobSeekerRegistered> envelope) {
    JobSeekerRegistered e = envelope.payload();
    return Subscribers.outcome(
        dispatcher.dispatch(
            NotificationType.SEEKER_WELCOME,
            EventFacts.forSeeker(e.jobSeekerId(), Map.of()),
            envelope.eventId()));
  }
}
