package org.jobsite.notification.application.subscriber;

import java.util.Objects;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.employer.contracts.events.EmployerVerificationRejected;
import org.jobsite.notification.application.command.NotificationDispatcher;
import org.jobsite.notification.domain.model.EventFacts;
import org.jobsite.notification.domain.model.NotificationType;

/** Consumes EmployerVerificationRejected and dispatches its notification (package section 8.2). */
public final class OnEmployerVerificationRejected
    implements IntegrationEventHandler<EmployerVerificationRejected> {

  public static final String NAME = Subscribers.PREFIX + "OnEmployerVerificationRejected";

  private final NotificationDispatcher dispatcher;

  public OnEmployerVerificationRejected(NotificationDispatcher dispatcher) {
    this.dispatcher = Objects.requireNonNull(dispatcher, "dispatcher");
  }

  @Override
  public Class<EmployerVerificationRejected> eventType() {
    return EmployerVerificationRejected.class;
  }

  @Override
  public String name() {
    return NAME;
  }

  @Override
  public Result<Void> handle(EventEnvelope<EmployerVerificationRejected> envelope) {
    EmployerVerificationRejected e = envelope.payload();
    return Subscribers.outcome(
        dispatcher.dispatch(
            NotificationType.EMPLOYER_VERIFICATION_REJECTED,
            EventFacts.forEmployer(
                e.employerId(), Subscribers.params("reason", Subscribers.cut(e.reason()))),
            envelope.eventId()));
  }
}
