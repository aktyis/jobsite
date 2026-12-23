package org.jobsite.applicationtracking.application.subscriber;

import java.util.Objects;
import org.jobsite.applicationtracking.application.command.RegisterJobClosure;
import org.jobsite.applicationtracking.application.command.RegisterJobClosureHandler;
import org.jobsite.applicationtracking.domain.model.ClosureReason;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.jobposting.contracts.events.JobSuspended;

/** #28 JobSuspended (also the first step of an admin removal, G-XQ-42). */
public final class OnJobSuspended implements IntegrationEventHandler<JobSuspended> {

  public static final String NAME = Subscribers.PREFIX + "OnJobSuspended";

  private final RegisterJobClosureHandler handler;

  public OnJobSuspended(RegisterJobClosureHandler handler) {
    this.handler = Objects.requireNonNull(handler, "handler");
  }

  @Override
  public Class<JobSuspended> eventType() {
    return JobSuspended.class;
  }

  @Override
  public String name() {
    return NAME;
  }

  @Override
  public Result<Void> handle(EventEnvelope<JobSuspended> envelope) {
    JobSuspended e = envelope.payload();
    return Subscribers.outcome(
        handler.handle(
            new RegisterJobClosure(
                e.jobPostingId(), ClosureReason.JOB_SUSPENDED, envelope.occurredAt())));
  }
}
