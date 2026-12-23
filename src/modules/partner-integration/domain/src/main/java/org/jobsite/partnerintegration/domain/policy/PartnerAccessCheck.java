package org.jobsite.partnerintegration.domain.policy;

import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.Role;
import org.jobsite.partnerintegration.domain.model.PartnerIntegrationErrors;
import org.jobsite.partnerintegration.domain.model.PartnerJobSite;

/** INV-BC08-11: only the partner's own user or an ADMIN manages mappings and imports. */
public final class PartnerAccessCheck {

  private PartnerAccessCheck() {}

  public static Result<Void> check(Actor actor, PartnerJobSite partner) {
    if (actor.hasRole(Role.ADMIN)) {
      return Result.success();
    }
    if (actor.userAccountId() != null
        && actor.userAccountId().equals(partner.contactUserAccountId())) {
      return Result.success();
    }
    return Result.failure(PartnerIntegrationErrors.notPartnerUser());
  }
}
