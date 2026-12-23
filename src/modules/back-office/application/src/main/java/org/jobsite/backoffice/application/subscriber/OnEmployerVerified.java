package org.jobsite.backoffice.application.subscriber;

import org.jobsite.backoffice.domain.repository.VerificationQueueRepository;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.employer.contracts.events.EmployerVerified;

/** #21a: a verified employer leaves the queue (also when the officer approved it). */
public final class OnEmployerVerified implements IntegrationEventHandler<EmployerVerified> {

  public static final String NAME = "back-office.OnEmployerVerified";

  private final VerificationQueueRepository queue;

  public OnEmployerVerified(VerificationQueueRepository queue) {
    this.queue = queue;
  }

  @Override
  public Class<EmployerVerified> eventType() {
    return EmployerVerified.class;
  }

  @Override
  public String name() {
    return NAME;
  }

  @Override
  public Result<Void> handle(EventEnvelope<EmployerVerified> envelope) {
    queue.delete(envelope.payload().employerId());
    return Result.success();
  }
}
