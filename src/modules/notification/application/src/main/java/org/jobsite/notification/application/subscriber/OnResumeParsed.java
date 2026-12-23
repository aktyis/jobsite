package org.jobsite.notification.application.subscriber;

import java.util.Objects;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.cvjobanalysis.contracts.events.ResumeParsed;
import org.jobsite.notification.application.command.NotificationDispatcher;
import org.jobsite.notification.domain.model.EventFacts;
import org.jobsite.notification.domain.model.NotificationType;

/** Consumes ResumeParsed and dispatches its notification (package section 8.2). */
public final class OnResumeParsed implements IntegrationEventHandler<ResumeParsed> {

  public static final String NAME = Subscribers.PREFIX + "OnResumeParsed";

  private final NotificationDispatcher dispatcher;

  public OnResumeParsed(NotificationDispatcher dispatcher) {
    this.dispatcher = Objects.requireNonNull(dispatcher, "dispatcher");
  }

  @Override
  public Class<ResumeParsed> eventType() {
    return ResumeParsed.class;
  }

  @Override
  public String name() {
    return NAME;
  }

  @Override
  public Result<Void> handle(EventEnvelope<ResumeParsed> envelope) {
    ResumeParsed e = envelope.payload();
    return Subscribers.outcome(
        dispatcher.dispatch(
            NotificationType.CV_REVIEW_REQUESTED,
            EventFacts.forSeeker(
                e.jobSeekerId(),
                Subscribers.params("needsReviewCount", String.valueOf(e.needsReviewCount()))),
            envelope.eventId()));
  }
}
