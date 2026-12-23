package org.jobsite.jobdiscovery.application.subscriber;

import java.util.Objects;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.jobposting.contracts.events.JobSuspended;

/** #28 JobSuspended. */
public final class OnJobSuspended implements IntegrationEventHandler<JobSuspended> {

  public static final String NAME = Subscribers.PREFIX + "OnJobSuspended";

  private final JobStatusChangeHandler handler;

  public OnJobSuspended(JobStatusChangeHandler handler) {
    this.handler = Objects.requireNonNull(handler, "handler");
  }

  @Override
  public Class<JobSuspended> eventType() {
    return JobSuspended.class;
  }

  @Override
  public String name() {
    return NAME;
  }

  @Override
  public Result<Void> handle(EventEnvelope<JobSuspended> envelope) {
    return handler.changeStatus(
        envelope.payload().jobPostingId(), "SUSPENDED", envelope.occurredAt());
  }
}
