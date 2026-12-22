package org.jobsite.partnerintegration.application.query;

import java.util.Objects;
import java.util.Optional;
import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.partnerintegration.contracts.api.PartnerSummaryView;
import org.jobsite.partnerintegration.domain.repository.PartnerJobSiteRepository;

/** One partner summary, or empty. */
public final class FindPartnerSummaryHandler
    implements QueryHandler<FindPartnerSummaryQuery, Optional<PartnerSummaryView>> {

  private final PartnerJobSiteRepository partners;

  public FindPartnerSummaryHandler(PartnerJobSiteRepository partners) {
    this.partners = Objects.requireNonNull(partners, "partners");
  }

  @Override
  public Class<FindPartnerSummaryQuery> queryType() {
    return FindPartnerSummaryQuery.class;
  }

  @Override
  public Result<Optional<PartnerSummaryView>> handle(FindPartnerSummaryQuery q) {
    return Result.success(partners.findById(q.partnerId()).map(PartnerSummaries::of));
  }
}
