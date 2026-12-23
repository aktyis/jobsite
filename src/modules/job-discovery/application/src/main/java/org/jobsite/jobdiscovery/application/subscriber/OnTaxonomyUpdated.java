package org.jobsite.jobdiscovery.application.subscriber;

import java.util.Objects;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.jobdiscovery.application.query.FilterValueCache;
import org.jobsite.taxonomy.contracts.events.TaxonomyUpdated;

/** #36 TaxonomyUpdated. */
public final class OnTaxonomyUpdated implements IntegrationEventHandler<TaxonomyUpdated> {

  public static final String NAME = Subscribers.PREFIX + "OnTaxonomyUpdated";

  private final FilterValueCache cache;

  public OnTaxonomyUpdated(FilterValueCache cache) {
    this.cache = Objects.requireNonNull(cache, "cache");
  }

  @Override
  public Class<TaxonomyUpdated> eventType() {
    return TaxonomyUpdated.class;
  }

  @Override
  public String name() {
    return NAME;
  }

  @Override
  public Result<Void> handle(EventEnvelope<TaxonomyUpdated> envelope) {
    cache.evictAll();
    return Result.success();
  }
}
