package org.jobsite.notification.application.subscriber;

import java.util.Objects;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.jobposting.contracts.events.JobSuspended;
import org.jobsite.notification.application.command.NotificationDispatcher;
import org.jobsite.notification.domain.model.EventFacts;
import org.jobsite.notification.domain.model.NotificationType;

/** Consumes JobSuspended and dispatches its notification (package section 8.2). */
public final class OnJobSuspended implements IntegrationEventHandler<JobSuspended> {

  public static final String NAME = Subscribers.PREFIX + "OnJobSuspended";

  private final NotificationDispatcher dispatcher;

  public OnJobSuspended(NotificationDispatcher dispatcher) {
    this.dispatcher = Objects.requireNonNull(dispatcher, "dispatcher");
  }

  @Override
  public Class<JobSuspended> eventType() {
    return JobSuspended.class;
  }

  @Override
  public String name() {
    return NAME;
  }

  @Override
  public Result<Void> handle(EventEnvelope<JobSuspended> envelope) {
    JobSuspended e = envelope.payload();
    EventFacts facts =
        new EventFacts(
            Subscribers.params("reason", e.reasonCode().name()),
            null,
            null,
            e.jobPostingId(),
            null,
            null,
            null);
    return Subscribers.outcome(
        dispatcher.dispatch(NotificationType.JOB_SUSPENDED, facts, envelope.eventId()));
  }
}
