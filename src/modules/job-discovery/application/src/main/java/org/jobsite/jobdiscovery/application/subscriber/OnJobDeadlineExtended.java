package org.jobsite.jobdiscovery.application.subscriber;

import java.util.Objects;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.jobposting.contracts.events.JobDeadlineExtended;

/** #24 JobDeadlineExtended. */
public final class OnJobDeadlineExtended implements IntegrationEventHandler<JobDeadlineExtended> {

  public static final String NAME = Subscribers.PREFIX + "OnJobDeadlineExtended";

  private final JobStatusChangeHandler handler;

  public OnJobDeadlineExtended(JobStatusChangeHandler handler) {
    this.handler = Objects.requireNonNull(handler, "handler");
  }

  @Override
  public Class<JobDeadlineExtended> eventType() {
    return JobDeadlineExtended.class;
  }

  @Override
  public String name() {
    return NAME;
  }

  @Override
  public Result<Void> handle(EventEnvelope<JobDeadlineExtended> envelope) {
    var e = envelope.payload();
    return handler.extendDeadline(e.jobPostingId(), e.newDeadline(), envelope.occurredAt());
  }
}
