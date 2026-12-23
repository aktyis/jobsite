package org.jobsite.applicationtracking.application.subscriber;

import java.util.Objects;
import org.jobsite.applicationtracking.application.command.RegisterJobClosure;
import org.jobsite.applicationtracking.application.command.RegisterJobClosureHandler;
import org.jobsite.applicationtracking.domain.model.ClosureReason;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.jobposting.contracts.events.JobExpired;

/** #26 JobExpired: register the closure; the worker closes the applications. */
public final class OnJobExpired implements IntegrationEventHandler<JobExpired> {

  public static final String NAME = Subscribers.PREFIX + "OnJobExpired";

  private final RegisterJobClosureHandler handler;

  public OnJobExpired(RegisterJobClosureHandler handler) {
    this.handler = Objects.requireNonNull(handler, "handler");
  }

  @Override
  public Class<JobExpired> eventType() {
    return JobExpired.class;
  }

  @Override
  public String name() {
    return NAME;
  }

  @Override
  public Result<Void> handle(EventEnvelope<JobExpired> envelope) {
    JobExpired e = envelope.payload();
    return Subscribers.outcome(
        handler.handle(
            new RegisterJobClosure(
                e.jobPostingId(), ClosureReason.JOB_EXPIRED, envelope.occurredAt())));
  }
}
