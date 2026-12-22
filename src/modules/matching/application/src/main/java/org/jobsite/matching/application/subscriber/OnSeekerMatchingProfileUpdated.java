package org.jobsite.matching.application.subscriber;

import java.util.Objects;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.cvjobanalysis.contracts.events.SeekerMatchingProfileUpdated;
import org.jobsite.matching.application.command.RefreshSeekerProjection;
import org.jobsite.matching.application.command.RefreshSeekerProjectionHandler;

/** #12 SeekerMatchingProfileUpdated. */
public final class OnSeekerMatchingProfileUpdated
    implements IntegrationEventHandler<SeekerMatchingProfileUpdated> {

  public static final String NAME = Subscribers.PREFIX + "OnSeekerMatchingProfileUpdated";

  private final RefreshSeekerProjectionHandler handler;

  public OnSeekerMatchingProfileUpdated(RefreshSeekerProjectionHandler handler) {
    this.handler = Objects.requireNonNull(handler, "handler");
  }

  @Override
  public Class<SeekerMatchingProfileUpdated> eventType() {
    return SeekerMatchingProfileUpdated.class;
  }

  @Override
  public String name() {
    return NAME;
  }

  @Override
  public Result<Void> handle(EventEnvelope<SeekerMatchingProfileUpdated> envelope) {
    SeekerMatchingProfileUpdated e = envelope.payload();
    return Subscribers.outcome(
        handler.handle(new RefreshSeekerProjection(e.jobSeekerId(), e.profileVersion())));
  }
}
