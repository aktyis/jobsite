package org.jobsite.matching.application.subscriber;

import java.util.Objects;
import org.jobsite.applicationtracking.contracts.events.JobApplied;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.matching.application.command.RecordApplication;
import org.jobsite.matching.application.command.RecordApplicationHandler;

/** #40 JobApplied (the payload has no time: the envelope time is the application time). */
public final class OnJobApplied implements IntegrationEventHandler<JobApplied> {

  public static final String NAME = Subscribers.PREFIX + "OnJobApplied";

  private final RecordApplicationHandler handler;

  public OnJobApplied(RecordApplicationHandler handler) {
    this.handler = Objects.requireNonNull(handler, "handler");
  }

  @Override
  public Class<JobApplied> eventType() {
    return JobApplied.class;
  }

  @Override
  public String name() {
    return NAME;
  }

  @Override
  public Result<Void> handle(EventEnvelope<JobApplied> envelope) {
    JobApplied e = envelope.payload();
    return Subscribers.outcome(
        handler.handle(
            new RecordApplication(
                e.applicationId(), e.jobSeekerId(), e.jobPostingId(), envelope.occurredAt())));
  }
}
