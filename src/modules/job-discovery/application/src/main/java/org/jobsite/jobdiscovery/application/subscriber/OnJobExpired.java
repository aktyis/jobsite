package org.jobsite.jobdiscovery.application.subscriber;

import java.util.Objects;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.jobposting.contracts.events.JobExpired;

/** #26 JobExpired. */
public final class OnJobExpired implements IntegrationEventHandler<JobExpired> {

  public static final String NAME = Subscribers.PREFIX + "OnJobExpired";

  private final JobStatusChangeHandler handler;

  public OnJobExpired(JobStatusChangeHandler handler) {
    this.handler = Objects.requireNonNull(handler, "handler");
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
    return handler.changeStatus(
        envelope.payload().jobPostingId(), "EXPIRED", envelope.occurredAt());
  }
}
