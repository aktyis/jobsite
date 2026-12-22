package org.jobsite.matching.application.subscriber;

import java.util.Objects;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.employer.contracts.events.EmployerReactivated;
import org.jobsite.matching.application.command.ReactivateEmployerJobs;
import org.jobsite.matching.application.command.ReactivateEmployerJobsHandler;

/** #51 EmployerReactivated. */
public final class OnEmployerReactivated implements IntegrationEventHandler<EmployerReactivated> {

  public static final String NAME = Subscribers.PREFIX + "OnEmployerReactivated";

  private final ReactivateEmployerJobsHandler handler;

  public OnEmployerReactivated(ReactivateEmployerJobsHandler handler) {
    this.handler = Objects.requireNonNull(handler, "handler");
  }

  @Override
  public Class<EmployerReactivated> eventType() {
    return EmployerReactivated.class;
  }

  @Override
  public String name() {
    return NAME;
  }

  @Override
  public Result<Void> handle(EventEnvelope<EmployerReactivated> envelope) {
    EmployerReactivated e = envelope.payload();
    return Subscribers.outcome(handler.handle(new ReactivateEmployerJobs(e.employerId())));
  }
}
