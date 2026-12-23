package org.jobsite.notification.application.subscriber;

import java.util.Map;
import java.util.Objects;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.employer.contracts.events.EmployerVerificationFailed;
import org.jobsite.notification.application.command.NotificationDispatcher;
import org.jobsite.notification.domain.model.EventFacts;
import org.jobsite.notification.domain.model.NotificationType;

/** Consumes EmployerVerificationFailed and dispatches its notification (package section 8.2). */
public final class OnEmployerVerificationFailed
    implements IntegrationEventHandler<EmployerVerificationFailed> {

  public static final String NAME = Subscribers.PREFIX + "OnEmployerVerificationFailed";

  private final NotificationDispatcher dispatcher;

  public OnEmployerVerificationFailed(NotificationDispatcher dispatcher) {
    this.dispatcher = Objects.requireNonNull(dispatcher, "dispatcher");
  }

  @Override
  public Class<EmployerVerificationFailed> eventType() {
    return EmployerVerificationFailed.class;
  }

  @Override
  public String name() {
    return NAME;
  }

  @Override
  public Result<Void> handle(EventEnvelope<EmployerVerificationFailed> envelope) {
    EmployerVerificationFailed e = envelope.payload();
    return Subscribers.outcome(
        dispatcher.dispatch(
            NotificationType.EMPLOYER_VERIFICATION_PENDING,
            EventFacts.forEmployer(e.employerId(), Map.of()),
            envelope.eventId()));
  }
}
