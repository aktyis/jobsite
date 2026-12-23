package org.jobsite.jobdiscovery.application.subscriber;

import java.util.Objects;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.jobposting.contracts.events.JobArchived;

/** #27 JobArchived. */
public final class OnJobArchived implements IntegrationEventHandler<JobArchived> {

  public static final String NAME = Subscribers.PREFIX + "OnJobArchived";

  private final JobStatusChangeHandler handler;

  public OnJobArchived(JobStatusChangeHandler handler) {
    this.handler = Objects.requireNonNull(handler, "handler");
  }

  @Override
  public Class<JobArchived> eventType() {
    return JobArchived.class;
  }

  @Override
  public String name() {
    return NAME;
  }

  @Override
  public Result<Void> handle(EventEnvelope<JobArchived> envelope) {
    return handler.changeStatus(
        envelope.payload().jobPostingId(), "ARCHIVED", envelope.occurredAt());
  }
}
