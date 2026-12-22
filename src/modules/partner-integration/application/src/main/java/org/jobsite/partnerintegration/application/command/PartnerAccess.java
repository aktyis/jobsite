package org.jobsite.partnerintegration.application.command;

import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.PartnerId;
import org.jobsite.partnerintegration.domain.model.PartnerIntegrationErrors;
import org.jobsite.partnerintegration.domain.model.PartnerJobSite;
import org.jobsite.partnerintegration.domain.policy.PartnerAccessCheck;
import org.jobsite.partnerintegration.domain.repository.PartnerJobSiteRepository;

/** Loads a partner for a command: NOT_FOUND, then the access check (INV-BC08-11). */
final class PartnerAccess {

  private PartnerAccess() {}

  static Result<PartnerJobSite> load(PartnerJobSiteRepository partners, PartnerId id) {
    return partners
        .findById(id)
        .map(Result::success)
        .orElseGet(() -> Result.failure(PartnerIntegrationErrors.notFound()));
  }

  static Result<PartnerJobSite> loadFor(
      PartnerJobSiteRepository partners, PartnerId id, Actor actor) {
    Result<PartnerJobSite> loaded = load(partners, id);
    if (loaded.isFailure()) {
      return loaded;
    }
    Result<Void> access = PartnerAccessCheck.check(actor, loaded.value());
    return access.isFailure() ? Result.failure(access.error()) : loaded;
  }
}
