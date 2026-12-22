package org.jobsite.cvjobanalysis.application.subscriber;

import java.util.Objects;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.cvjobanalysis.application.command.RebuildReason;
import org.jobsite.cvjobanalysis.application.command.RebuildSeekerProfile;
import org.jobsite.cvjobanalysis.application.command.RebuildSeekerProfileHandler;
import org.jobsite.jobseekerprofile.contracts.events.JobSeekerReactivated;

/** #48 JobSeekerReactivated: rebuild from the current BC-04 profile. */
public final class OnJobSeekerReactivated implements IntegrationEventHandler<JobSeekerReactivated> {

  public static final String NAME = Subscribers.PREFIX + "OnJobSeekerReactivated";

  private final RebuildSeekerProfileHandler handler;

  public OnJobSeekerReactivated(RebuildSeekerProfileHandler handler) {
    this.handler = Objects.requireNonNull(handler, "handler");
  }

  @Override
  public Class<JobSeekerReactivated> eventType() {
    return JobSeekerReactivated.class;
  }

  @Override
  public String name() {
    return NAME;
  }

  @Override
  public Result<Void> handle(EventEnvelope<JobSeekerReactivated> envelope) {
    JobSeekerReactivated e = envelope.payload();
    return Subscribers.outcome(
        handler.handle(new RebuildSeekerProfile(e.jobSeekerId(), RebuildReason.REACTIVATED)));
  }
}
