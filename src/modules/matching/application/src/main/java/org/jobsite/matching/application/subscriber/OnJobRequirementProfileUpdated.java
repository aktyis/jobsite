package org.jobsite.matching.application.subscriber;

import java.util.Objects;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.cvjobanalysis.contracts.events.JobRequirementProfileUpdated;
import org.jobsite.matching.application.command.RefreshJobProjection;
import org.jobsite.matching.application.command.RefreshJobProjectionHandler;

/** #13 JobRequirementProfileUpdated. */
public final class OnJobRequirementProfileUpdated
    implements IntegrationEventHandler<JobRequirementProfileUpdated> {

  public static final String NAME = Subscribers.PREFIX + "OnJobRequirementProfileUpdated";

  private final RefreshJobProjectionHandler handler;

  public OnJobRequirementProfileUpdated(RefreshJobProjectionHandler handler) {
    this.handler = Objects.requireNonNull(handler, "handler");
  }

  @Override
  public Class<JobRequirementProfileUpdated> eventType() {
    return JobRequirementProfileUpdated.class;
  }

  @Override
  public String name() {
    return NAME;
  }

  @Override
  public Result<Void> handle(EventEnvelope<JobRequirementProfileUpdated> envelope) {
    JobRequirementProfileUpdated e = envelope.payload();
    return Subscribers.outcome(
        handler.handle(new RefreshJobProjection(e.jobPostingId(), e.profileVersion())));
  }
}
