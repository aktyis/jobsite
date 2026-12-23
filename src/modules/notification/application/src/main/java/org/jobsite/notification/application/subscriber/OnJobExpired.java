package org.jobsite.notification.application.subscriber;

import java.util.Objects;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.jobposting.contracts.events.JobExpired;
import org.jobsite.notification.application.command.JobTitles;
import org.jobsite.notification.application.command.NotificationDispatcher;
import org.jobsite.notification.domain.model.EventFacts;
import org.jobsite.notification.domain.model.NotificationType;

/** Consumes JobExpired and dispatches its notification (package section 8.2). */
public final class OnJobExpired implements IntegrationEventHandler<JobExpired> {

  public static final String NAME = Subscribers.PREFIX + "OnJobExpired";

  private final NotificationDispatcher dispatcher;
  private final JobTitles titles;

  public OnJobExpired(NotificationDispatcher dispatcher, JobTitles titles) {
    this.dispatcher = Objects.requireNonNull(dispatcher, "dispatcher");
    this.titles = Objects.requireNonNull(titles, "titles");
  }

  @Override
  public Class<JobExpired> eventType() {
    return JobExpired.class;
  }

  @Override
  public String name() {
    return NAME;
  }

  @Override
  public Result<Void> handle(EventEnvelope<JobExpired> envelope) {
    JobExpired e = envelope.payload();
    Result<String> title = titles.titleOf(e.jobPostingId());
    if (title.isFailure()) {
      return Result.failure(title.error());
    }
    EventFacts facts =
        new EventFacts(
            Subscribers.params("jobTitle", title.value()),
            null,
            null,
            e.jobPostingId(),
            null,
            null,
            null);
    return Subscribers.outcome(
        dispatcher.dispatch(NotificationType.JOB_EXPIRED_RENEWAL_OFFER, facts, envelope.eventId()));
  }
}
