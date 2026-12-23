package org.jobsite.notification.application.subscriber;

import java.util.Objects;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.matching.contracts.events.ShortlistGenerated;
import org.jobsite.notification.application.command.JobTitles;
import org.jobsite.notification.application.command.NotificationDispatcher;
import org.jobsite.notification.domain.model.EventFacts;
import org.jobsite.notification.domain.model.NotificationType;

/** Consumes ShortlistGenerated and dispatches its notification (package section 8.2). */
public final class OnShortlistGenerated implements IntegrationEventHandler<ShortlistGenerated> {

  public static final String NAME = Subscribers.PREFIX + "OnShortlistGenerated";

  private final NotificationDispatcher dispatcher;
  private final JobTitles titles;

  public OnShortlistGenerated(NotificationDispatcher dispatcher, JobTitles titles) {
    this.dispatcher = Objects.requireNonNull(dispatcher, "dispatcher");
    this.titles = Objects.requireNonNull(titles, "titles");
  }

  @Override
  public Class<ShortlistGenerated> eventType() {
    return ShortlistGenerated.class;
  }

  @Override
  public String name() {
    return NAME;
  }

  @Override
  public Result<Void> handle(EventEnvelope<ShortlistGenerated> envelope) {
    ShortlistGenerated e = envelope.payload();
    Result<String> title = titles.titleOf(e.jobPostingId());
    if (title.isFailure()) {
      return Result.failure(title.error());
    }
    EventFacts facts =
        new EventFacts(
            Subscribers.params(
                "candidateCount", String.valueOf(e.candidateCount()), "jobTitle", title.value()),
            null,
            e.employerId(),
            e.jobPostingId(),
            null,
            null,
            null);
    return Subscribers.outcome(
        dispatcher.dispatch(NotificationType.SHORTLIST_READY, facts, envelope.eventId()));
  }
}
