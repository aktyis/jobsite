package org.jobsite.matching.application.subscriber;

import java.util.Objects;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.jobseekerprofile.contracts.events.ProfileVisibilityChanged;
import org.jobsite.matching.application.command.ChangeSeekerVisibility;
import org.jobsite.matching.application.command.ChangeSeekerVisibilityHandler;

/** #7 ProfileVisibilityChanged (anything but PUBLIC hides the seeker). */
public final class OnProfileVisibilityChanged
    implements IntegrationEventHandler<ProfileVisibilityChanged> {

  public static final String NAME = Subscribers.PREFIX + "OnProfileVisibilityChanged";

  private final ChangeSeekerVisibilityHandler handler;

  public OnProfileVisibilityChanged(ChangeSeekerVisibilityHandler handler) {
    this.handler = Objects.requireNonNull(handler, "handler");
  }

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
    ProfileVisibilityChanged e = envelope.payload();
    return Subscribers.outcome(
        handler.handle(
            new ChangeSeekerVisibility(e.jobSeekerId(), "PUBLIC".equals(e.visibility()))));
  }
}
