package org.jobsite.jobdiscovery.application.subscriber;

import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.jobseekerprofile.contracts.events.ProfileVisibilityChanged;

/** #7 (changes nothing in BC-12) ProfileVisibilityChanged. */
public final class OnProfileVisibilityChanged
    implements IntegrationEventHandler<ProfileVisibilityChanged> {

  public static final String NAME = Subscribers.PREFIX + "OnProfileVisibilityChanged";

  public OnProfileVisibilityChanged() {}

  @Override
  public Class<ProfileVisibilityChanged> eventType() {
    return ProfileVisibilityChanged.class;
  }

  @Override
  public String name() {
    return NAME;
  }

  @Override
  public Result<Void> handle(EventEnvelope<ProfileVisibilityChanged> envelope) {
    return Result.success();
  }
}
