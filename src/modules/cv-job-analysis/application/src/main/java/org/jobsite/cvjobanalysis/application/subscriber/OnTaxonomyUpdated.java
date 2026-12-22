package org.jobsite.cvjobanalysis.application.subscriber;

import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.cvjobanalysis.application.command.ScheduleReNormalization;
import org.jobsite.cvjobanalysis.application.command.ScheduleReNormalizationHandler;
import org.jobsite.cvjobanalysis.domain.model.ChangeType;
import org.jobsite.cvjobanalysis.domain.model.TaxonomyChange;
import org.jobsite.cvjobanalysis.domain.model.TaxonomyChangeSet;
import org.jobsite.cvjobanalysis.domain.model.TaxonomyItemType;
import org.jobsite.taxonomy.contracts.events.TaxonomyUpdated;

/** #36 TaxonomyUpdated: schedule re-normalization of the profiles that use a changed code. */
public final class OnTaxonomyUpdated implements IntegrationEventHandler<TaxonomyUpdated> {

  public static final String NAME = Subscribers.PREFIX + "OnTaxonomyUpdated";

  private final ScheduleReNormalizationHandler handler;

  public OnTaxonomyUpdated(ScheduleReNormalizationHandler handler) {
    this.handler = Objects.requireNonNull(handler, "handler");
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
    TaxonomyUpdated e = envelope.payload();
    Set<TaxonomyChange> mapped = new LinkedHashSet<>();
    for (org.jobsite.taxonomy.contracts.events.TaxonomyChange c : e.changes()) {
      if (c.itemType() == org.jobsite.taxonomy.contracts.events.TaxonomyItemType.REFERENCE_ITEM) {
        continue;
      }
      mapped.add(
          new TaxonomyChange(
              TaxonomyItemType.valueOf(c.itemType().name()),
              c.code(),
              ChangeType.valueOf(c.changeType().name())));
    }
    if (mapped.isEmpty()) {
      return Result.success();
    }
    return Subscribers.outcome(
        handler.handle(
            new ScheduleReNormalization(new TaxonomyChangeSet(e.taxonomyVersion(), mapped))));
  }
}
