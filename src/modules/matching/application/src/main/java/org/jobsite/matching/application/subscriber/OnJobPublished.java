package org.jobsite.matching.application.subscriber;

import java.util.Objects;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.jobposting.contracts.events.JobPublished;
import org.jobsite.matching.application.command.MarkJobRecommendable;
import org.jobsite.matching.application.command.MarkJobRecommendableHandler;

/** #22 JobPublished. */
public final class OnJobPublished implements IntegrationEventHandler<JobPublished> {

  public static final String NAME = Subscribers.PREFIX + "OnJobPublished";

  private final MarkJobRecommendableHandler handler;

  public OnJobPublished(MarkJobRecommendableHandler handler) {
    this.handler = Objects.requireNonNull(handler, "handler");
  }

  @Override
  public Class<JobPublished> eventType() {
    return JobPublished.class;
  }

  @Override
  public String name() {
    return NAME;
  }

  @Override
  public Result<Void> handle(EventEnvelope<JobPublished> envelope) {
    JobPublished e = envelope.payload();
    return Subscribers.outcome(
        handler.handle(new MarkJobRecommendable(e.jobPostingId(), e.employerId())));
  }
}
