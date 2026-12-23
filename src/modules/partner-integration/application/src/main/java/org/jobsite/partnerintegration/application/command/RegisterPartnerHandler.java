package org.jobsite.partnerintegration.application.command;

import java.time.Clock;
import java.util.Objects;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.IdGenerator;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.PartnerId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.partnerintegration.domain.model.OrganizationName;
import org.jobsite.partnerintegration.domain.model.PartnerIntegrationErrors;
import org.jobsite.partnerintegration.domain.model.PartnerJobSite;
import org.jobsite.partnerintegration.domain.model.TechnicalContact;
import org.jobsite.partnerintegration.domain.model.WebsiteUrl;
import org.jobsite.partnerintegration.domain.repository.PartnerJobSiteRepository;
import org.jobsite.partnerintegration.domain.service.PartnerJobSiteFactory;

/**
 * Order (slice plan S1): value validation, one partner per user (G-XQ-13), unique website, create.
 * A unique-key race is turned into the same two codes by the repository. No event (A01).
 */
public final class RegisterPartnerHandler
    implements CommandHandler<RegisterPartnerCommand, PartnerId> {

  private final PartnerJobSiteRepository partners;
  private final PartnerJobSiteFactory factory;
  private final Clock clock;
  private final IdGenerator ids;

  public RegisterPartnerHandler(
      PartnerJobSiteRepository partners,
      PartnerJobSiteFactory factory,
      Clock clock,
      IdGenerator ids) {
    this.partners = Objects.requireNonNull(partners, "partners");
    this.factory = Objects.requireNonNull(factory, "factory");
    this.clock = Objects.requireNonNull(clock, "clock");
    this.ids = Objects.requireNonNull(ids, "ids");
  }

  @Override
  public Class<RegisterPartnerCommand> commandType() {
    return RegisterPartnerCommand.class;
  }

  @Override
  public Result<PartnerId> handle(RegisterPartnerCommand c) {
    Result<OrganizationName> name = OrganizationName.of(c.organizationName());
    Result<WebsiteUrl> site = WebsiteUrl.of(c.website());
    Result<TechnicalContact> contact =
        TechnicalContact.of(c.contactName(), c.contactEmail(), c.contactPhone());
    Result<Void> valid = Result.firstFailure(name, site, contact);
    if (valid.isFailure()) {
      return Result.failure(valid.error());
    }
    UserAccountId user = c.actor().userAccountId();
    if (partners.findByContactUserAccountId(user).isPresent()) {
      return Result.failure(PartnerIntegrationErrors.userAlreadyPartner());
    }
    if (partners.existsByWebsiteKey(site.value().uniquenessKey())) {
      return Result.failure(PartnerIntegrationErrors.duplicateWebsite());
    }
    PartnerId id = PartnerId.newId(ids);
    Result<PartnerJobSite> created =
        factory.register(id, name.value(), site.value(), contact.value(), user, clock.instant());
    if (created.isFailure()) {
      return Result.failure(created.error());
    }
    return partners.add(created.value()).map(v -> id);
  }
}
