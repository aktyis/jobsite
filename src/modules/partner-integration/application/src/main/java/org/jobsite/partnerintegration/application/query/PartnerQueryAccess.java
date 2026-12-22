package org.jobsite.partnerintegration.application.query;

import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.PartnerId;
import org.jobsite.partnerintegration.domain.model.PartnerIntegrationErrors;
import org.jobsite.partnerintegration.domain.model.PartnerJobSite;
import org.jobsite.partnerintegration.domain.policy.PartnerAccessCheck;
import org.jobsite.partnerintegration.domain.repository.PartnerJobSiteRepository;

/** NOT_FOUND, then the owner-or-ADMIN check, for the partner-scoped queries. */
final class PartnerQueryAccess {

  private PartnerQueryAccess() {}

  static Result<PartnerJobSite> loadFor(
      PartnerJobSiteRepository partners, PartnerId id, Actor actor) {
    PartnerJobSite partner = partners.findById(id).orElse(null);
    if (partner == null) {
      return Result.failure(PartnerIntegrationErrors.notFound());
    }
    Result<Void> access = PartnerAccessCheck.check(actor, partner);
    return access.isFailure() ? Result.failure(access.error()) : Result.success(partner);
  }
}
