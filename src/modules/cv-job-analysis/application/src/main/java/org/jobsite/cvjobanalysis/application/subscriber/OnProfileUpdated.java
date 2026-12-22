package org.jobsite.cvjobanalysis.application.subscriber;

import java.util.Objects;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.cvjobanalysis.application.command.RebuildReason;
import org.jobsite.cvjobanalysis.application.command.RebuildSeekerProfile;
import org.jobsite.cvjobanalysis.application.command.RebuildSeekerProfileHandler;
import org.jobsite.jobseekerprofile.contracts.events.ProfileUpdated;

/** #4 ProfileUpdated: rebuild the seeker profile. */
public final class OnProfileUpdated implements IntegrationEventHandler<ProfileUpdated> {

  public static final String NAME = Subscribers.PREFIX + "OnProfileUpdated";

  private final RebuildSeekerProfileHandler handler;

  public OnProfileUpdated(RebuildSeekerProfileHandler handler) {
    this.handler = Objects.requireNonNull(handler, "handler");
  }

  @Override
  public Class<ProfileUpdated> eventType() {
    return ProfileUpdated.class;
  }

  @Override
  public String name() {
    return NAME;
  }

  @Override
  public Result<Void> handle(EventEnvelope<ProfileUpdated> envelope) {
    ProfileUpdated e = envelope.payload();
    return Subscribers.outcome(
        handler.handle(new RebuildSeekerProfile(e.jobSeekerId(), RebuildReason.PROFILE_UPDATED)));
  }
}
