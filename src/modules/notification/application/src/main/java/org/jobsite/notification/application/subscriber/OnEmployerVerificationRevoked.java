package org.jobsite.notification.application.subscriber;

import java.util.Objects;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.employer.contracts.events.EmployerVerificationRevoked;
import org.jobsite.notification.application.command.NotificationDispatcher;
import org.jobsite.notification.domain.model.EventFacts;
import org.jobsite.notification.domain.model.NotificationType;

/** Consumes EmployerVerificationRevoked and dispatches its notification (package section 8.2). */
public final class OnEmployerVerificationRevoked
    implements IntegrationEventHandler<EmployerVerificationRevoked> {

  public static final String NAME = Subscribers.PREFIX + "OnEmployerVerificationRevoked";

  private final NotificationDispatcher dispatcher;

  public OnEmployerVerificationRevoked(NotificationDispatcher dispatcher) {
    this.dispatcher = Objects.requireNonNull(dispatcher, "dispatcher");
  }

  @Override
  public Class<EmployerVerificationRevoked> eventType() {
    return EmployerVerificationRevoked.class;
  }

  @Override
  public String name() {
    return NAME;
  }

  @Override
  public Result<Void> handle(EventEnvelope<EmployerVerificationRevoked> envelope) {
    EmployerVerificationRevoked e = envelope.payload();
    return Subscribers.outcome(
        dispatcher.dispatch(
            NotificationType.EMPLOYER_VERIFICATION_REVOKED,
            EventFacts.forEmployer(
                e.employerId(), Subscribers.params("reason", Subscribers.cut(e.reason()))),
            envelope.eventId()));
  }
}
