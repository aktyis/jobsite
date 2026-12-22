package org.jobsite.matching.application.subscriber;

import java.util.Objects;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.employer.contracts.events.EmployerDeactivated;
import org.jobsite.matching.application.command.DeactivateEmployerJobs;
import org.jobsite.matching.application.command.DeactivateEmployerJobsHandler;

/** #21d EmployerDeactivated. */
public final class OnEmployerDeactivated implements IntegrationEventHandler<EmployerDeactivated> {

  public static final String NAME = Subscribers.PREFIX + "OnEmployerDeactivated";

  private final DeactivateEmployerJobsHandler handler;

  public OnEmployerDeactivated(DeactivateEmployerJobsHandler handler) {
    this.handler = Objects.requireNonNull(handler, "handler");
  }

  @Override
  public Class<EmployerDeactivated> eventType() {
    return EmployerDeactivated.class;
  }

  @Override
  public String name() {
    return NAME;
  }

  @Override
  public Result<Void> handle(EventEnvelope<EmployerDeactivated> envelope) {
    EmployerDeactivated e = envelope.payload();
    return Subscribers.outcome(handler.handle(new DeactivateEmployerJobs(e.employerId())));
  }
}
