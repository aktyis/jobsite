package org.jobsite.partnerintegration.application.command;

import java.time.Clock;
import java.util.Objects;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.partnerintegration.domain.model.PartnerJobSite;
import org.jobsite.partnerintegration.domain.port.JobSchemaCompliancePort;
import org.jobsite.partnerintegration.domain.repository.PartnerJobSiteRepository;

/** NOT_FOUND, NOT_PARTNER_USER, the standard schema from BC-07, then {@code activateMapping}. */
public final class ActivateDataMappingHandler
    implements CommandHandler<ActivateDataMappingCommand, Void> {

  private final PartnerJobSiteRepository partners;
  private final JobSchemaCompliancePort schema;
  private final Clock clock;

  public ActivateDataMappingHandler(
      PartnerJobSiteRepository partners, JobSchemaCompliancePort schema, Clock clock) {
    this.partners = Objects.requireNonNull(partners, "partners");
    this.schema = Objects.requireNonNull(schema, "schema");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  @Override
  public Class<ActivateDataMappingCommand> commandType() {
    return ActivateDataMappingCommand.class;
  }

  @Override
  public Result<Void> handle(ActivateDataMappingCommand c) {
    Result<PartnerJobSite> loaded = PartnerAccess.loadFor(partners, c.partnerId(), c.actor());
    if (loaded.isFailure()) {
      return Result.failure(loaded.error());
    }
    PartnerJobSite partner = loaded.value();
    Result<Void> activated =
        partner.activateMapping(c.version(), schema.standardSchema(), clock.instant());
    if (activated.isFailure()) {
      return activated;
    }
    return partners.save(partner);
  }
}
