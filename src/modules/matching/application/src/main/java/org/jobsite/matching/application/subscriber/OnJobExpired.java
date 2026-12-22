package org.jobsite.matching.application.subscriber;

import java.util.Objects;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.jobposting.contracts.events.JobExpired;
import org.jobsite.matching.application.command.MarkJobNotRecommendable;
import org.jobsite.matching.application.command.MarkJobNotRecommendableHandler;
import org.jobsite.matching.application.command.NotRecommendableCause;

/** #26 JobExpired. */
public final class OnJobExpired implements IntegrationEventHandler<JobExpired> {

  public static final String NAME = Subscribers.PREFIX + "OnJobExpired";

  private final MarkJobNotRecommendableHandler handler;

  public OnJobExpired(MarkJobNotRecommendableHandler handler) {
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
            new MarkJobNotRecommendable(e.jobPostingId(), NotRecommendableCause.EXPIRED)));
  }
}
