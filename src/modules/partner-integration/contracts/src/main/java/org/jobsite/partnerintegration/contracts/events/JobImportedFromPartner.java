package org.jobsite.partnerintegration.contracts.events;

import java.net.URI;
import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.buildingblocks.contracts.IntegrationEventType;
import org.jobsite.buildingblocks.sharedkernel.PartnerId;
import org.jobsite.buildingblocks.sharedkernel.schemaorg.CanonicalJobPosting;

/**
 * Event Map #35 JobImportedFromPartner.
 *
 * <p>One accepted partner CSV row, translated to the Schema.org Published Language (G-XQ-04). BC-07
 * decides new vs update. Partition key: {@code partnerId} (keeps per-partner, and therefore
 * per-ref, order).
 *
 * @param partnerId the partner
 * @param externalJobRef the partner's job identifier
 * @param canonicalJob the posting in the kernel Schema.org shape
 * @param sourceUrl backlink to the posting on the partner site
 * @param sourceName source attribution (version 1 field, G-XQ-08)
 */
@IntegrationEventType(
    name = "JobImportedFromPartner",
    version = 1,
    aggregateType = "PartnerJobSite")
public record JobImportedFromPartner(
    PartnerId partnerId,
    String externalJobRef,
    CanonicalJobPosting canonicalJob,
    URI sourceUrl,
    String sourceName)
    implements IntegrationEvent {

  @Override
  public String aggregateId() {
    return partnerId.toString();
  }
}
