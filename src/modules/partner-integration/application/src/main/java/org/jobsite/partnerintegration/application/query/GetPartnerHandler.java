package org.jobsite.partnerintegration.application.query;

import java.util.Objects;
import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.partnerintegration.domain.model.DataMappingVersion;
import org.jobsite.partnerintegration.domain.model.PartnerJobSite;
import org.jobsite.partnerintegration.domain.repository.PartnerJobSiteRepository;

/** Reads a partner as {@link PartnerDetailsView}. */
public final class GetPartnerHandler implements QueryHandler<GetPartnerQuery, PartnerDetailsView> {

  private final PartnerJobSiteRepository partners;

  public GetPartnerHandler(PartnerJobSiteRepository partners) {
    this.partners = Objects.requireNonNull(partners, "partners");
  }

  @Override
  public Class<GetPartnerQuery> queryType() {
    return GetPartnerQuery.class;
  }

  @Override
  public Result<PartnerDetailsView> handle(GetPartnerQuery q) {
    Result<PartnerJobSite> loaded = PartnerQueryAccess.loadFor(partners, q.partnerId(), q.actor());
    if (loaded.isFailure()) {
      return Result.failure(loaded.error());
    }
    PartnerJobSite p = loaded.value();
    return Result.success(
        new PartnerDetailsView(
            p.id(),
            p.status().name(),
            p.organizationName().value(),
            p.website().value(),
            p.isMoLRecommended(),
            p.activeMapping().map(DataMappingVersion::version).orElse(null),
            p.registeredAt(),
            p.approvedAt(),
            p.technicalContact().name(),
            p.technicalContact().email(),
            p.technicalContact().phone(),
            p.contactUserAccountId(),
            p.suspensionReason()));
  }
}
