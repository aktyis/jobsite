package org.jobsite.partnerintegration.domain.service;

import java.time.Instant;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.PartnerId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.partnerintegration.domain.model.OrganizationName;
import org.jobsite.partnerintegration.domain.model.PartnerJobSite;
import org.jobsite.partnerintegration.domain.model.TechnicalContact;
import org.jobsite.partnerintegration.domain.model.WebsiteUrl;

/** Creates a REGISTERED partner without mappings (INV-BC08-01). */
public final class PartnerJobSiteFactory {

  public Result<PartnerJobSite> register(
      PartnerId id,
      OrganizationName name,
      WebsiteUrl site,
      TechnicalContact contact,
      UserAccountId contactUser,
      Instant now) {
    return Result.success(PartnerJobSite.create(id, name, site, contact, contactUser, now));
  }
}
