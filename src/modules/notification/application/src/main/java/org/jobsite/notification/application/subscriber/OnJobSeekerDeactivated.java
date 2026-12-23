package org.jobsite.notification.application.subscriber;

import java.util.Objects;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.jobseekerprofile.contracts.events.JobSeekerDeactivated;
import org.jobsite.notification.application.command.NotificationDispatcher;
import org.jobsite.notification.domain.model.EventFacts;
import org.jobsite.notification.domain.model.NotificationType;

/** Consumes JobSeekerDeactivated and dispatches its notification (package section 8.2). */
public final class OnJobSeekerDeactivated implements IntegrationEventHandler<JobSeekerDeactivated> {

  public static final String NAME = Subscribers.PREFIX + "OnJobSeekerDeactivated";

  private final NotificationDispatcher dispatcher;

  public OnJobSeekerDeactivated(NotificationDispatcher dispatcher) {
    this.dispatcher = Objects.requireNonNull(dispatcher, "dispatcher");
  }

  @Override
  public Class<JobSeekerDeactivated> eventType() {
    return JobSeekerDeactivated.class;
  }

  @Override
  public String name() {
    return NAME;
  }

  @Override
  public Result<Void> handle(EventEnvelope<JobSeekerDeactivated> envelope) {
    JobSeekerDeactivated e = envelope.payload();
    return Subscribers.outcome(
        dispatcher.dispatch(
            NotificationType.SEEKER_DEACTIVATED,
            EventFacts.forSeeker(
                e.jobSeekerId(),
                e.byAdmin()
                    ? Subscribers.params("byAdmin", "true", "reason", Subscribers.cut(e.reason()))
                    : Subscribers.params("byAdmin", "false")),
            envelope.eventId()));
  }
}
