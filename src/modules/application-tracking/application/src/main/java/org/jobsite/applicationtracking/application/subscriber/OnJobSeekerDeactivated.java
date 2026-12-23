package org.jobsite.applicationtracking.application.subscriber;

import java.util.Objects;
import org.jobsite.applicationtracking.application.command.HideApplicantApplications;
import org.jobsite.applicationtracking.application.command.HideApplicantApplicationsHandler;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.jobseekerprofile.contracts.events.JobSeekerDeactivated;

/** #9 JobSeekerDeactivated: the event has no timestamp, the envelope time guards the state. */
public final class OnJobSeekerDeactivated implements IntegrationEventHandler<JobSeekerDeactivated> {

  public static final String NAME = Subscribers.PREFIX + "OnJobSeekerDeactivated";

  private final HideApplicantApplicationsHandler handler;

  public OnJobSeekerDeactivated(HideApplicantApplicationsHandler handler) {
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
    return Subscribers.outcome(
        handler.handle(new HideApplicantApplications(e.jobSeekerId(), envelope.occurredAt())));
  }
}
