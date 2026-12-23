package org.jobsite.matching.application.subscriber;

import java.util.Objects;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.jobseekerprofile.contracts.events.JobSeekerReactivated;
import org.jobsite.matching.application.command.ReactivateSeeker;
import org.jobsite.matching.application.command.ReactivateSeekerHandler;

/** #48 JobSeekerReactivated. */
public final class OnJobSeekerReactivated implements IntegrationEventHandler<JobSeekerReactivated> {

  public static final String NAME = Subscribers.PREFIX + "OnJobSeekerReactivated";

  private final ReactivateSeekerHandler handler;

  public OnJobSeekerReactivated(ReactivateSeekerHandler handler) {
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
    return Subscribers.outcome(handler.handle(new ReactivateSeeker(e.jobSeekerId())));
  }
}
