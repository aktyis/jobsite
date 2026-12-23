package org.jobsite.jobdiscovery.application.subscriber;

import java.util.Objects;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.jobdiscovery.application.command.SuspendAlertsForSeeker;
import org.jobsite.jobdiscovery.application.command.SuspendAlertsForSeekerHandler;
import org.jobsite.jobseekerprofile.contracts.events.JobSeekerDeactivated;

/** #9 JobSeekerDeactivated. */
public final class OnJobSeekerDeactivated implements IntegrationEventHandler<JobSeekerDeactivated> {

  public static final String NAME = Subscribers.PREFIX + "OnJobSeekerDeactivated";

  private final SuspendAlertsForSeekerHandler handler;

  public OnJobSeekerDeactivated(SuspendAlertsForSeekerHandler handler) {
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
    var e = envelope.payload();
    return Subscribers.outcome(
        handler.handle(new SuspendAlertsForSeeker(e.jobSeekerId(), envelope.occurredAt())));
  }
}
