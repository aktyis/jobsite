package org.jobsite.jobdiscovery.application.subscriber;

import java.util.Objects;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.jobdiscovery.application.command.MatchSavedSearches;
import org.jobsite.jobdiscovery.application.command.MatchSavedSearchesHandler;
import org.jobsite.jobposting.contracts.events.JobPublished;

/**
 * #22 JobPublished: index the listing, then emit alerts for the saved searches it matches. A
 * redelivery or a resume upserts again but never alerts a pair twice (INV-BC12-10).
 */
public final class OnJobPublished implements IntegrationEventHandler<JobPublished> {

  public static final String NAME = Subscribers.PREFIX + "OnJobPublished";

  private final ListingProjector projector;
  private final MatchSavedSearchesHandler matcher;

  public OnJobPublished(ListingProjector projector, MatchSavedSearchesHandler matcher) {
    this.projector = Objects.requireNonNull(projector, "projector");
    this.matcher = Objects.requireNonNull(matcher, "matcher");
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
    var id = envelope.payload().jobPostingId();
    var projected = projector.project(id, envelope.occurredAt());
    if (!projected.isSuccess()) {
      return Result.failure(projected.error());
    }
    if (projected.value().filter(d -> d.searchable()).isEmpty()) {
      return Result.success();
    }
    return Subscribers.outcome(matcher.handle(new MatchSavedSearches(id)));
  }
}
