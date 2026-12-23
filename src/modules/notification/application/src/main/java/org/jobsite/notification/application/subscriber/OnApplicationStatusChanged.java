package org.jobsite.notification.application.subscriber;

import java.util.Objects;
import org.jobsite.applicationtracking.contracts.events.ApplicationStatusChanged;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.notification.application.command.JobTitles;
import org.jobsite.notification.application.command.NotificationDispatcher;
import org.jobsite.notification.domain.model.EventFacts;
import org.jobsite.notification.domain.model.NotificationType;

/** Consumes ApplicationStatusChanged and dispatches its notification (package section 8.2). */
public final class OnApplicationStatusChanged
    implements IntegrationEventHandler<ApplicationStatusChanged> {

  public static final String NAME = Subscribers.PREFIX + "OnApplicationStatusChanged";

  private final NotificationDispatcher dispatcher;
  private final JobTitles titles;

  public OnApplicationStatusChanged(NotificationDispatcher dispatcher, JobTitles titles) {
    this.dispatcher = Objects.requireNonNull(dispatcher, "dispatcher");
    this.titles = Objects.requireNonNull(titles, "titles");
  }

  @Override
  public Class<ApplicationStatusChanged> eventType() {
    return ApplicationStatusChanged.class;
  }

  @Override
  public String name() {
    return NAME;
  }

  @Override
  public Result<Void> handle(EventEnvelope<ApplicationStatusChanged> envelope) {
    ApplicationStatusChanged e = envelope.payload();
    if (e.jobSeekerId() == null) {
      return Result.success();
    }
    Result<String> title = titles.titleOf(e.jobPostingId());
    if (title.isFailure()) {
      return Result.failure(title.error());
    }
    EventFacts facts =
        new EventFacts(
            Subscribers.params(
                "oldStatus", e.oldStatus(), "newStatus", e.newStatus(), "jobTitle", title.value()),
            e.jobSeekerId(),
            null,
            e.jobPostingId(),
            e.applicationId(),
            null,
            null);
    return Subscribers.outcome(
        dispatcher.dispatch(
            NotificationType.APPLICATION_STATUS_CHANGED, facts, envelope.eventId()));
  }
}
