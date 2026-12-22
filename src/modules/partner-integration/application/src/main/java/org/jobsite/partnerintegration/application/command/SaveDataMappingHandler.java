package org.jobsite.partnerintegration.application.command;

import java.time.Clock;
import java.util.Objects;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.partnerintegration.domain.model.PartnerJobSite;
import org.jobsite.partnerintegration.domain.repository.PartnerJobSiteRepository;

/**
 * NOT_FOUND, NOT_PARTNER_USER, then the aggregate; allowed in every partner status (Q-BC08-P22).
 */
public final class SaveDataMappingHandler
    implements CommandHandler<SaveDataMappingCommand, Integer> {

  private final PartnerJobSiteRepository partners;
  private final Clock clock;

  public SaveDataMappingHandler(PartnerJobSiteRepository partners, Clock clock) {
    this.partners = Objects.requireNonNull(partners, "partners");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  @Override
  public Class<SaveDataMappingCommand> commandType() {
    return SaveDataMappingCommand.class;
  }

  @Override
  public Result<Integer> handle(SaveDataMappingCommand c) {
    Result<PartnerJobSite> loaded = PartnerAccess.loadFor(partners, c.partnerId(), c.actor());
    if (loaded.isFailure()) {
      return Result.failure(loaded.error());
    }
    PartnerJobSite partner = loaded.value();
    Result<Integer> saved = partner.saveDraftMapping(c.mappings(), clock.instant());
    if (saved.isFailure()) {
      return saved;
    }
    Result<Void> stored = partners.save(partner);
    return stored.isFailure() ? Result.failure(stored.error()) : saved;
  }
}
