package org.jobsite.jobdiscovery.application.subscriber;

import java.util.Objects;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.jobdiscovery.application.command.ResumeAlertsForSeeker;
import org.jobsite.jobdiscovery.application.command.ResumeAlertsForSeekerHandler;
import org.jobsite.jobseekerprofile.contracts.events.JobSeekerReactivated;

/** #48 JobSeekerReactivated. */
public final class OnJobSeekerReactivated implements IntegrationEventHandler<JobSeekerReactivated> {

  public static final String NAME = Subscribers.PREFIX + "OnJobSeekerReactivated";

  private final ResumeAlertsForSeekerHandler handler;

  public OnJobSeekerReactivated(ResumeAlertsForSeekerHandler handler) {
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
    var e = envelope.payload();
    return Subscribers.outcome(
        handler.handle(new ResumeAlertsForSeeker(e.jobSeekerId(), envelope.occurredAt())));
  }
}
