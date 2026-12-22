package org.jobsite.matching.application.subscriber;

import java.util.Objects;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.jobposting.contracts.events.JobArchived;
import org.jobsite.matching.application.command.MarkJobNotRecommendable;
import org.jobsite.matching.application.command.MarkJobNotRecommendableHandler;
import org.jobsite.matching.application.command.NotRecommendableCause;

/** #27 JobArchived. */
public final class OnJobArchived implements IntegrationEventHandler<JobArchived> {

  public static final String NAME = Subscribers.PREFIX + "OnJobArchived";

  private final MarkJobNotRecommendableHandler handler;

  public OnJobArchived(MarkJobNotRecommendableHandler handler) {
    this.handler = Objects.requireNonNull(handler, "handler");
  }

  @Override
  public Class<JobArchived> eventType() {
    return JobArchived.class;
  }

  @Override
  public String name() {
    return NAME;
  }

  @Override
  public Result<Void> handle(EventEnvelope<JobArchived> envelope) {
    JobArchived e = envelope.payload();
    return Subscribers.outcome(
        handler.handle(
            new MarkJobNotRecommendable(e.jobPostingId(), NotRecommendableCause.ARCHIVED)));
  }
}
