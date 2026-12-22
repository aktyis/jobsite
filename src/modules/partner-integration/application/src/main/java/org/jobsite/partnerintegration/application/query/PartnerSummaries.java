package org.jobsite.partnerintegration.application.query;

import org.jobsite.partnerintegration.contracts.api.PartnerSummaryView;
import org.jobsite.partnerintegration.domain.model.DataMappingVersion;
import org.jobsite.partnerintegration.domain.model.PartnerJobSite;

/** Maps a partner to the published summary (no contact data). */
final class PartnerSummaries {

  private PartnerSummaries() {}

  static PartnerSummaryView of(PartnerJobSite p) {
    return new PartnerSummaryView(
        p.id(),
        p.organizationName().value(),
        p.website().value(),
        p.status().name(),
        p.isMoLRecommended(),
        p.activeMapping().map(DataMappingVersion::version).orElse(null),
        p.registeredAt(),
        p.approvedAt());
  }
}
