package org.jobsite.backoffice.domain.port;

import java.util.Set;
import org.jobsite.backoffice.domain.model.PagedItems;
import org.jobsite.backoffice.domain.model.PartnerSummary;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.AdminId;
import org.jobsite.buildingblocks.sharedkernel.PartnerId;

/** BC-08 partner administration. */
public interface PartnerAdministrationPort {

  Result<Void> approve(PartnerId id, AdminId admin);

  Result<Void> setMoLRecommended(PartnerId id, AdminId admin, boolean recommended);

  Result<Void> suspend(PartnerId id, AdminId admin, String reason);

  Result<Void> reinstate(PartnerId id, AdminId admin);

  Result<PagedItems<PartnerSummary>> list(Set<String> statuses, int page, int size);
}
