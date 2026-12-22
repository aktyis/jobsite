package org.jobsite.matching.application.subscriber;

import java.util.Objects;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.jobposting.contracts.events.JobPaused;
import org.jobsite.matching.application.command.MarkJobNotRecommendable;
import org.jobsite.matching.application.command.MarkJobNotRecommendableHandler;
import org.jobsite.matching.application.command.NotRecommendableCause;

/** #25 JobPaused. */
public final class OnJobPaused implements IntegrationEventHandler<JobPaused> {

  public static final String NAME = Subscribers.PREFIX + "OnJobPaused";

  private final MarkJobNotRecommendableHandler handler;

  public OnJobPaused(MarkJobNotRecommendableHandler handler) {
    this.handler = Objects.requireNonNull(handler, "handler");
  }

  @Override
  public Class<JobPaused> eventType() {
    return JobPaused.class;
  }

  @Override
  public String name() {
    return NAME;
  }

  @Override
  public Result<Void> handle(EventEnvelope<JobPaused> envelope) {
    JobPaused e = envelope.payload();
    return Subscribers.outcome(
        handler.handle(
            new MarkJobNotRecommendable(e.jobPostingId(), NotRecommendableCause.PAUSED)));
  }
}
