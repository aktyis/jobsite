package org.jobsite.matching.application.subscriber;

import java.util.Objects;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.jobseekerprofile.contracts.events.JobSeekerDeactivated;
import org.jobsite.matching.application.command.DeactivateSeeker;
import org.jobsite.matching.application.command.DeactivateSeekerHandler;

/** #9 JobSeekerDeactivated. */
public final class OnJobSeekerDeactivated implements IntegrationEventHandler<JobSeekerDeactivated> {

  public static final String NAME = Subscribers.PREFIX + "OnJobSeekerDeactivated";

  private final DeactivateSeekerHandler handler;

  public OnJobSeekerDeactivated(DeactivateSeekerHandler handler) {
    this.handler = Objects.requireNonNull(handler, "handler");
  }

  @Override
  public Class<JobSeekerDeactivated> eventType() {
    return JobSeekerDeactivated.class;
  }

  @Override
  public String name() {
    return NAME;
  }

  @Override
  public Result<Void> handle(EventEnvelope<JobSeekerDeactivated> envelope) {
    JobSeekerDeactivated e = envelope.payload();
    return Subscribers.outcome(handler.handle(new DeactivateSeeker(e.jobSeekerId())));
  }
}
