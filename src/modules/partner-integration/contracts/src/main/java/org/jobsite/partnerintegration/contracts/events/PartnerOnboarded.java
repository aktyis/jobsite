package org.jobsite.partnerintegration.contracts.events;

import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.buildingblocks.contracts.IntegrationEventType;
import org.jobsite.buildingblocks.sharedkernel.PartnerId;

/**
 * Event Map #34 PartnerOnboarded.
 *
 * <p>An administrator approved a partner job site. Partition key: {@code partnerId}.
 *
 * @param partnerId the partner
 * @param organizationName the partner organisation's name (not personal data; R18-safe, XR-25)
 */
@IntegrationEventType(name = "PartnerOnboarded", version = 1, aggregateType = "PartnerJobSite")
public record PartnerOnboarded(PartnerId partnerId, String organizationName)
    implements IntegrationEvent {

  @Override
  public String aggregateId() {
    return partnerId.toString();
  }
}
