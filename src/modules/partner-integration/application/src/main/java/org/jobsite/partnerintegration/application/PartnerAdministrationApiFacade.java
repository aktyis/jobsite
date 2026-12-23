package org.jobsite.partnerintegration.application;

import java.util.Objects;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.AdminId;
import org.jobsite.buildingblocks.sharedkernel.PartnerId;
import org.jobsite.partnerintegration.application.command.ApprovePartnerCommand;
import org.jobsite.partnerintegration.application.command.ReinstatePartnerCommand;
import org.jobsite.partnerintegration.application.command.SetMoLRecommendedCommand;
import org.jobsite.partnerintegration.application.command.SuspendPartnerCommand;
import org.jobsite.partnerintegration.contracts.api.PartnerAdministrationApi;

/** The published admin API over the command bus (K-47: provider rule). */
final class PartnerAdministrationApiFacade implements PartnerAdministrationApi {

  private final CommandBus bus;

  PartnerAdministrationApiFacade(CommandBus bus) {
    this.bus = Objects.requireNonNull(bus, "bus");
  }

  @Override
  public Result<Void> approve(PartnerId id, AdminId adminId) {
    return bus.send(new ApprovePartnerCommand(id, adminId));
  }

  @Override
  public Result<Void> setMoLRecommended(PartnerId id, AdminId adminId, boolean recommended) {
    return bus.send(new SetMoLRecommendedCommand(id, adminId, recommended));
  }

  @Override
  public Result<Void> suspend(PartnerId id, AdminId adminId, String reason) {
    return bus.send(new SuspendPartnerCommand(id, adminId, reason));
  }

  @Override
  public Result<Void> reinstate(PartnerId id, AdminId adminId) {
    return bus.send(new ReinstatePartnerCommand(id, adminId));
  }
}
