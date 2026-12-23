package org.jobsite.notification.application.subscriber;

import java.util.Objects;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.matching.contracts.events.MatchGenerated;
import org.jobsite.notification.application.command.JobTitles;
import org.jobsite.notification.application.command.NotificationDispatcher;
import org.jobsite.notification.domain.model.EventFacts;
import org.jobsite.notification.domain.model.NotificationType;

/** Consumes MatchGenerated and dispatches its notification (package section 8.2). */
public final class OnMatchGenerated implements IntegrationEventHandler<MatchGenerated> {

  public static final String NAME = Subscribers.PREFIX + "OnMatchGenerated";

  private final NotificationDispatcher dispatcher;
  private final JobTitles titles;

  public OnMatchGenerated(NotificationDispatcher dispatcher, JobTitles titles) {
    this.dispatcher = Objects.requireNonNull(dispatcher, "dispatcher");
    this.titles = Objects.requireNonNull(titles, "titles");
  }

  @Override
  public Class<MatchGenerated> eventType() {
    return MatchGenerated.class;
  }

  @Override
  public String name() {
    return NAME;
  }

  @Override
  public Result<Void> handle(EventEnvelope<MatchGenerated> envelope) {
    MatchGenerated e = envelope.payload();
    Result<String> title = titles.titleOf(e.jobPostingId());
    if (title.isFailure()) {
      return Result.failure(title.error());
    }
    EventFacts facts =
        new EventFacts(
            Subscribers.params(
                "jobTitle", title.value(), "matchScore", String.valueOf(e.matchScore())),
            e.jobSeekerId(),
            null,
            e.jobPostingId(),
            null,
            null,
            null);
    return Subscribers.outcome(
        dispatcher.dispatch(NotificationType.NEW_MATCH, facts, envelope.eventId()));
  }
}
