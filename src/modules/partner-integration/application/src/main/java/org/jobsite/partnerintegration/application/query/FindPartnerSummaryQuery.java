package org.jobsite.partnerintegration.application.query;

import java.util.Optional;
import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.sharedkernel.PartnerId;
import org.jobsite.partnerintegration.contracts.api.PartnerSummaryView;

/** Backs {@code PartnerDirectoryReader.findById}; no actor (BC-14 authorizes). */
public record FindPartnerSummaryQuery(PartnerId partnerId)
    implements Query<Optional<PartnerSummaryView>> {}
