package org.jobsite.partnerintegration.domain.event;

import java.net.URI;
import java.time.Instant;
import org.jobsite.buildingblocks.domain.DomainEvent;
import org.jobsite.buildingblocks.sharedkernel.PartnerId;
import org.jobsite.buildingblocks.sharedkernel.schemaorg.CanonicalJobPosting;

/** Domain events of a partner job site (package §8.1); mapped to contracts by the handlers. */
public sealed interface PartnerEvent extends DomainEvent {

  /** An administrator approved the partner. */
  record Onboarded(PartnerId partnerId, String organizationName, Instant occurredAt)
      implements PartnerEvent {}

  /** One row was translated, tagged and found compliant. */
  record JobImported(
      PartnerId partnerId,
      String externalJobRef,
      CanonicalJobPosting canonicalJob,
      URI sourceUrl,
      String sourceName,
      Instant occurredAt)
      implements PartnerEvent {}
}
