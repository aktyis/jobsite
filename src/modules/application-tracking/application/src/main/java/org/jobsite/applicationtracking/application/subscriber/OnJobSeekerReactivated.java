package org.jobsite.applicationtracking.application.subscriber;

import java.util.Objects;
import org.jobsite.applicationtracking.application.command.ShowApplicantApplications;
import org.jobsite.applicationtracking.application.command.ShowApplicantApplicationsHandler;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.jobseekerprofile.contracts.events.JobSeekerReactivated;

/**
 * #48 JobSeekerReactivated: guarded by the envelope time, not by the payload field (Q-BC13-P13).
 */
public final class OnJobSeekerReactivated implements IntegrationEventHandler<JobSeekerReactivated> {

  public static final String NAME = Subscribers.PREFIX + "OnJobSeekerReactivated";

  private final ShowApplicantApplicationsHandler handler;

  public OnJobSeekerReactivated(ShowApplicantApplicationsHandler handler) {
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
        handler.handle(new ShowApplicantApplications(e.jobSeekerId(), envelope.occurredAt())));
  }
}
