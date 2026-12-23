package org.jobsite.jobdiscovery.application.subscriber;

import java.util.Objects;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.jobposting.contracts.events.JobPaused;

/** #25 JobPaused. */
public final class OnJobPaused implements IntegrationEventHandler<JobPaused> {

  public static final String NAME = Subscribers.PREFIX + "OnJobPaused";

  private final JobStatusChangeHandler handler;

  public OnJobPaused(JobStatusChangeHandler handler) {
    this.handler = Objects.requireNonNull(handler, "handler");
  }

  @Override
  public Class<JobPaused> eventType() {
    return JobPaused.class;
  }

  @Override
  public String name() {
    return NAME;
  }

  @Override
  public Result<Void> handle(EventEnvelope<JobPaused> envelope) {
    return handler.changeStatus(envelope.payload().jobPostingId(), "PAUSED", envelope.occurredAt());
  }
}
