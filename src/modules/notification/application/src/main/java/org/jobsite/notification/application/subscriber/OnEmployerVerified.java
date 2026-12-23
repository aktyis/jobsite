package org.jobsite.notification.application.subscriber;

import java.util.Map;
import java.util.Objects;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.employer.contracts.events.EmployerVerified;
import org.jobsite.notification.application.command.NotificationDispatcher;
import org.jobsite.notification.domain.model.EventFacts;
import org.jobsite.notification.domain.model.NotificationType;

/** Consumes EmployerVerified and dispatches its notification (package section 8.2). */
public final class OnEmployerVerified implements IntegrationEventHandler<EmployerVerified> {

  public static final String NAME = Subscribers.PREFIX + "OnEmployerVerified";

  private final NotificationDispatcher dispatcher;

  public OnEmployerVerified(NotificationDispatcher dispatcher) {
    this.dispatcher = Objects.requireNonNull(dispatcher, "dispatcher");
  }

  @Override
  public Class<EmployerVerified> eventType() {
    return EmployerVerified.class;
  }

  @Override
  public String name() {
    return NAME;
  }

  @Override
  public Result<Void> handle(EventEnvelope<EmployerVerified> envelope) {
    EmployerVerified e = envelope.payload();
    return Subscribers.outcome(
        dispatcher.dispatch(
            NotificationType.EMPLOYER_VERIFIED,
            EventFacts.forEmployer(e.employerId(), Map.of()),
            envelope.eventId()));
  }
}
