package org.jobsite.notification.application.subscriber;

import java.util.Objects;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.jobdiscovery.contracts.events.SavedSearchMatched;
import org.jobsite.notification.application.command.JobTitles;
import org.jobsite.notification.application.command.NotificationDispatcher;
import org.jobsite.notification.domain.model.EventFacts;
import org.jobsite.notification.domain.model.NotificationType;

/** Consumes SavedSearchMatched and dispatches its notification (package section 8.2). */
public final class OnSavedSearchMatched implements IntegrationEventHandler<SavedSearchMatched> {

  public static final String NAME = Subscribers.PREFIX + "OnSavedSearchMatched";

  private final NotificationDispatcher dispatcher;
  private final JobTitles titles;

  public OnSavedSearchMatched(NotificationDispatcher dispatcher, JobTitles titles) {
    this.dispatcher = Objects.requireNonNull(dispatcher, "dispatcher");
    this.titles = Objects.requireNonNull(titles, "titles");
  }

  @Override
  public Class<SavedSearchMatched> eventType() {
    return SavedSearchMatched.class;
  }

  @Override
  public String name() {
    return NAME;
  }

  @Override
  public Result<Void> handle(EventEnvelope<SavedSearchMatched> envelope) {
    SavedSearchMatched e = envelope.payload();
    Result<String> title = titles.titleOf(e.jobPostingId());
    if (title.isFailure()) {
      return Result.failure(title.error());
    }
    EventFacts facts =
        new EventFacts(
            Subscribers.params("jobTitle", title.value()),
            e.jobSeekerId(),
            null,
            e.jobPostingId(),
            null,
            null,
            e.delivery());
    return Subscribers.outcome(
        dispatcher.dispatch(NotificationType.SAVED_SEARCH_ALERT, facts, envelope.eventId()));
  }
}
