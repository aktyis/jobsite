package org.jobsite.matching.application.subscriber;

import java.util.Objects;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.matching.application.command.ScheduleFullRecalculation;
import org.jobsite.matching.application.command.ScheduleFullRecalculationHandler;
import org.jobsite.matching.contracts.events.MatchingWeightsChanged;

/** #18 (own event): re-rank everything in the background. */
public final class OnMatchingWeightsChanged
    implements IntegrationEventHandler<MatchingWeightsChanged> {

  public static final String NAME = Subscribers.PREFIX + "OnMatchingWeightsChanged";

  private final ScheduleFullRecalculationHandler handler;

  public OnMatchingWeightsChanged(ScheduleFullRecalculationHandler handler) {
    this.handler = Objects.requireNonNull(handler, "handler");
  }

  @Override
  public Class<MatchingWeightsChanged> eventType() {
    return MatchingWeightsChanged.class;
  }

  @Override
  public String name() {
    return NAME;
  }

  @Override
  public Result<Void> handle(EventEnvelope<MatchingWeightsChanged> envelope) {
    return Subscribers.outcome(handler.handle(new ScheduleFullRecalculation()));
  }
}
