package org.jobsite.notification.application.subscriber;

import java.util.Objects;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.employer.contracts.events.EmployerDeactivated;
import org.jobsite.notification.application.command.NotificationDispatcher;
import org.jobsite.notification.domain.model.EventFacts;
import org.jobsite.notification.domain.model.NotificationType;

/** Consumes EmployerDeactivated and dispatches its notification (package section 8.2). */
public final class OnEmployerDeactivated implements IntegrationEventHandler<EmployerDeactivated> {

  public static final String NAME = Subscribers.PREFIX + "OnEmployerDeactivated";

  private final NotificationDispatcher dispatcher;

  public OnEmployerDeactivated(NotificationDispatcher dispatcher) {
    this.dispatcher = Objects.requireNonNull(dispatcher, "dispatcher");
  }

  @Override
  public Class<EmployerDeactivated> eventType() {
    return EmployerDeactivated.class;
  }

  @Override
  public String name() {
    return NAME;
  }

  @Override
  public Result<Void> handle(EventEnvelope<EmployerDeactivated> envelope) {
    EmployerDeactivated e = envelope.payload();
    return Subscribers.outcome(
        dispatcher.dispatch(
            NotificationType.EMPLOYER_DEACTIVATED,
            EventFacts.forEmployer(
                e.employerId(), Subscribers.params("reason", Subscribers.cut(e.reason()))),
            envelope.eventId()));
  }
}
