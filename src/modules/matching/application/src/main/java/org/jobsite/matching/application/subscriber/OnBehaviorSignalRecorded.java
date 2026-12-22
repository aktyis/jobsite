package org.jobsite.matching.application.subscriber;

import java.util.Objects;
import org.jobsite.activitytracking.contracts.events.BehaviorSignalRecorded;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.matching.application.command.RecordBehaviorSignal;
import org.jobsite.matching.application.command.RecordBehaviorSignalHandler;

/** #37 BehaviorSignalRecorded (an invalid weight is rejected). */
public final class OnBehaviorSignalRecorded
    implements IntegrationEventHandler<BehaviorSignalRecorded> {

  public static final String NAME = Subscribers.PREFIX + "OnBehaviorSignalRecorded";

  private final RecordBehaviorSignalHandler handler;

  public OnBehaviorSignalRecorded(RecordBehaviorSignalHandler handler) {
    this.handler = Objects.requireNonNull(handler, "handler");
  }

  @Override
  public Class<BehaviorSignalRecorded> eventType() {
    return BehaviorSignalRecorded.class;
  }

  @Override
  public String name() {
    return NAME;
  }

  @Override
  public Result<Void> handle(EventEnvelope<BehaviorSignalRecorded> envelope) {
    BehaviorSignalRecorded e = envelope.payload();
    return Subscribers.outcome(
        handler.handle(
            new RecordBehaviorSignal(
                e.jobSeekerId(), e.jobPostingId(), e.signalType(), e.weight(), e.occurredAt())));
  }
}
