package org.jobsite.partnerintegration.application.query;

import java.util.Objects;
import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.buildingblocks.contracts.Page;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.partnerintegration.contracts.api.PartnerSummaryView;
import org.jobsite.partnerintegration.domain.model.PartnerPage;
import org.jobsite.partnerintegration.domain.repository.PartnerJobSiteRepository;

/** A page of partner summaries, newest registration first. */
public final class ListPartnersHandler
    implements QueryHandler<ListPartnersQuery, Page<PartnerSummaryView>> {

  private final PartnerJobSiteRepository partners;

  public ListPartnersHandler(PartnerJobSiteRepository partners) {
    this.partners = Objects.requireNonNull(partners, "partners");
  }

  @Override
  public Class<ListPartnersQuery> queryType() {
    return ListPartnersQuery.class;
  }

  @Override
  public Result<Page<PartnerSummaryView>> handle(ListPartnersQuery q) {
    PartnerPage found = partners.list(q.statuses(), q.page(), q.size());
    return Result.success(
        new Page<>(
            found.items().stream().map(PartnerSummaries::of).toList(),
            q.page(),
            q.size(),
            found.totalItems()));
  }
}
