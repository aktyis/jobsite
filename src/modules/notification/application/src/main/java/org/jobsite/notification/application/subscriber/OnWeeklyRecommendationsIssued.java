package org.jobsite.notification.application.subscriber;

import java.util.Objects;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.matching.contracts.events.WeeklyRecommendationsIssued;
import org.jobsite.notification.application.command.NotificationDispatcher;
import org.jobsite.notification.domain.model.EventFacts;
import org.jobsite.notification.domain.model.NotificationType;

/** Consumes WeeklyRecommendationsIssued and dispatches its notification (package section 8.2). */
public final class OnWeeklyRecommendationsIssued
    implements IntegrationEventHandler<WeeklyRecommendationsIssued> {

  public static final String NAME = Subscribers.PREFIX + "OnWeeklyRecommendationsIssued";

  private final NotificationDispatcher dispatcher;

  public OnWeeklyRecommendationsIssued(NotificationDispatcher dispatcher) {
    this.dispatcher = Objects.requireNonNull(dispatcher, "dispatcher");
  }

  @Override
  public Class<WeeklyRecommendationsIssued> eventType() {
    return WeeklyRecommendationsIssued.class;
  }

  @Override
  public String name() {
    return NAME;
  }

  @Override
  public Result<Void> handle(EventEnvelope<WeeklyRecommendationsIssued> envelope) {
    WeeklyRecommendationsIssued e = envelope.payload();
    return Subscribers.outcome(
        dispatcher.dispatch(
            NotificationType.WEEKLY_RECOMMENDATIONS,
            EventFacts.forSeeker(
                e.jobSeekerId(),
                Subscribers.params("count", String.valueOf(e.recommendationIds().size()))),
            envelope.eventId()));
  }
}
