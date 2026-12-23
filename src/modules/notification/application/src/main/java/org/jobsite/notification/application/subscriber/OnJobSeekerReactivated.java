package org.jobsite.notification.application.subscriber;

import java.util.Objects;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.jobseekerprofile.contracts.events.JobSeekerReactivated;
import org.jobsite.notification.application.command.NotificationDispatcher;
import org.jobsite.notification.domain.model.EventFacts;
import org.jobsite.notification.domain.model.NotificationType;

/** Consumes JobSeekerReactivated and dispatches its notification (package section 8.2). */
public final class OnJobSeekerReactivated implements IntegrationEventHandler<JobSeekerReactivated> {

  public static final String NAME = Subscribers.PREFIX + "OnJobSeekerReactivated";

  private final NotificationDispatcher dispatcher;

  public OnJobSeekerReactivated(NotificationDispatcher dispatcher) {
    this.dispatcher = Objects.requireNonNull(dispatcher, "dispatcher");
  }

  @Override
  public Class<JobSeekerReactivated> eventType() {
    return JobSeekerReactivated.class;
  }

  @Override
  public String name() {
    return NAME;
  }

  @Override
  public Result<Void> handle(EventEnvelope<JobSeekerReactivated> envelope) {
    JobSeekerReactivated e = envelope.payload();
    return Subscribers.outcome(
        dispatcher.dispatch(
            NotificationType.SEEKER_REACTIVATED,
            EventFacts.forSeeker(
                e.jobSeekerId(), Subscribers.params("byAdmin", String.valueOf(e.byAdmin()))),
            envelope.eventId()));
  }
}
