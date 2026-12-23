package org.jobsite.notification.application.subscriber;

import java.util.Map;
import java.util.Objects;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.cvjobanalysis.contracts.events.ResumeParsingFailed;
import org.jobsite.notification.application.command.NotificationDispatcher;
import org.jobsite.notification.domain.model.EventFacts;
import org.jobsite.notification.domain.model.NotificationType;

/** Consumes ResumeParsingFailed and dispatches its notification (package section 8.2). */
public final class OnResumeParsingFailed implements IntegrationEventHandler<ResumeParsingFailed> {

  public static final String NAME = Subscribers.PREFIX + "OnResumeParsingFailed";

  private final NotificationDispatcher dispatcher;

  public OnResumeParsingFailed(NotificationDispatcher dispatcher) {
    this.dispatcher = Objects.requireNonNull(dispatcher, "dispatcher");
  }

  @Override
  public Class<ResumeParsingFailed> eventType() {
    return ResumeParsingFailed.class;
  }

  @Override
  public String name() {
    return NAME;
  }

  @Override
  public Result<Void> handle(EventEnvelope<ResumeParsingFailed> envelope) {
    ResumeParsingFailed e = envelope.payload();
    return Subscribers.outcome(
        dispatcher.dispatch(
            NotificationType.CV_PARSING_FAILED,
            EventFacts.forSeeker(e.jobSeekerId(), Map.of()),
            envelope.eventId()));
  }
}
