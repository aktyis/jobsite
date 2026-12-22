package org.jobsite.partnerintegration.application.query;

import java.util.Set;
import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.contracts.Page;
import org.jobsite.partnerintegration.contracts.api.PartnerSummaryView;
import org.jobsite.partnerintegration.domain.model.PartnerStatus;

/** Backs {@code PartnerDirectoryReader.list}; arguments are already validated. */
public record ListPartnersQuery(Set<PartnerStatus> statuses, int page, int size)
    implements Query<Page<PartnerSummaryView>> {}
