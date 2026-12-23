package org.jobsite.matching.application.subscriber;

import java.util.Objects;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.jobposting.contracts.events.JobSuspended;
import org.jobsite.matching.application.command.MarkJobNotRecommendable;
import org.jobsite.matching.application.command.MarkJobNotRecommendableHandler;
import org.jobsite.matching.application.command.NotRecommendableCause;

/** #28 JobSuspended. */
public final class OnJobSuspended implements IntegrationEventHandler<JobSuspended> {

  public static final String NAME = Subscribers.PREFIX + "OnJobSuspended";

  private final MarkJobNotRecommendableHandler handler;

  public OnJobSuspended(MarkJobNotRecommendableHandler handler) {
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
            new MarkJobNotRecommendable(e.jobPostingId(), NotRecommendableCause.SUSPENDED)));
  }
}
