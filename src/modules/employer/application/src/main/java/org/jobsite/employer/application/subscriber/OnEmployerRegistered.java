package org.jobsite.employer.application.subscriber;

import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.employer.contracts.events.EmployerRegistered;

/**
 * Acknowledges the module's own #19. The kernel relays the events of one aggregate in order (K-50),
 * and an event type without an in-process subscriber is only released by the throttled {@code
 * publishUnrouted} sweep; routing #19 here keeps the own #20 that follows it for the same employer
 * from waiting on that sweep (SAGA-EV-1 opens the request on #20). No state change.
 */
public final class OnEmployerRegistered implements IntegrationEventHandler<EmployerRegistered> {

  @Override
  public Class<EmployerRegistered> eventType() {
    return EmployerRegistered.class;
  }

  @Override
  public String name() {
    return "employer.OnEmployerRegistered";
  }

  @Override
  public Result<Void> handle(EventEnvelope<EmployerRegistered> envelope) {
    return Result.success();
  }
}
