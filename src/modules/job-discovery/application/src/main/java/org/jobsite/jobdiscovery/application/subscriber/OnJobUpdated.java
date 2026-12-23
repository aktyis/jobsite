package org.jobsite.jobdiscovery.application.subscriber;

import java.util.Objects;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.jobposting.contracts.events.JobUpdated;

/** #23 JobUpdated. */
public final class OnJobUpdated implements IntegrationEventHandler<JobUpdated> {

  public static final String NAME = Subscribers.PREFIX + "OnJobUpdated";

  private final ListingProjector projector;

  public OnJobUpdated(ListingProjector projector) {
    this.projector = Objects.requireNonNull(projector, "projector");
  }

  @Override
  public Class<JobUpdated> eventType() {
    return JobUpdated.class;
  }

  @Override
  public String name() {
    return NAME;
  }

  @Override
  public Result<Void> handle(EventEnvelope<JobUpdated> envelope) {
    var projected = projector.project(envelope.payload().jobPostingId(), envelope.occurredAt());
    return projected.isSuccess() ? Result.success() : Result.failure(projected.error());
  }
}
