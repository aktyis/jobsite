package org.jobsite.notification.application.subscriber;

import java.util.Map;
import java.util.Objects;
import org.jobsite.applicationtracking.contracts.events.JobApplied;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.notification.application.command.JobTitles;
import org.jobsite.notification.application.command.NotificationDispatcher;
import org.jobsite.notification.domain.model.EventFacts;
import org.jobsite.notification.domain.model.NotificationType;

/** Consumes JobApplied and dispatches its notification (package section 8.2). */
public final class OnJobApplied implements IntegrationEventHandler<JobApplied> {

  public static final String NAME = Subscribers.PREFIX + "OnJobApplied";

  private final NotificationDispatcher dispatcher;
  private final JobTitles titles;

  public OnJobApplied(NotificationDispatcher dispatcher, JobTitles titles) {
    this.dispatcher = Objects.requireNonNull(dispatcher, "dispatcher");
    this.titles = Objects.requireNonNull(titles, "titles");
  }

  @Override
  public Class<JobApplied> eventType() {
    return JobApplied.class;
  }

  @Override
  public String name() {
    return NAME;
  }

  @Override
  public Result<Void> handle(EventEnvelope<JobApplied> envelope) {
    JobApplied e = envelope.payload();
    Result<String> title = titles.titleOf(e.jobPostingId());
    if (title.isFailure()) {
      return Result.failure(title.error());
    }
    Map<String, String> params = Subscribers.params("jobTitle", title.value());
    Result<?> confirmation =
        dispatcher.dispatch(
            NotificationType.APPLICATION_CONFIRMATION,
            new EventFacts(
                params, e.jobSeekerId(), null, e.jobPostingId(), e.applicationId(), null, null),
            envelope.eventId());
    if (confirmation.isFailure()) {
      return Subscribers.outcome(confirmation);
    }
    return Subscribers.outcome(
        dispatcher.dispatch(
            NotificationType.NEW_APPLICATION,
            new EventFacts(
                params, null, e.employerId(), e.jobPostingId(), e.applicationId(), null, null),
            envelope.eventId()));
  }
}
