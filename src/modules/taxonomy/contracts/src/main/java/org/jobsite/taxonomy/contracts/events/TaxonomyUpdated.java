package org.jobsite.taxonomy.contracts.events;

import java.util.List;
import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.buildingblocks.contracts.IntegrationEventType;
import org.jobsite.buildingblocks.sharedkernel.TaxonomyVersion;

/**
 * Event Map #36 TaxonomyUpdated.
 *
 * <p>Published by BC-02 when a taxonomy release is published ({@code PublishTaxonomyRelease}). One
 * constant ordering key ({@code "taxonomy"}) so releases are delivered in version order (BC-02
 * §8.1, Foundations §6.3).
 *
 * @param taxonomyVersion the published release version (JSON number)
 * @param changes the changes of this release
 */
@IntegrationEventType(name = "TaxonomyUpdated", version = 1, aggregateType = "TaxonomyRelease")
public record TaxonomyUpdated(TaxonomyVersion taxonomyVersion, List<TaxonomyChange> changes)
    implements IntegrationEvent {

  /** Constant partition key of every taxonomy release. */
  public static final String AGGREGATE_ID = "taxonomy";

  @Override
  public String aggregateId() {
    return AGGREGATE_ID;
  }
}
