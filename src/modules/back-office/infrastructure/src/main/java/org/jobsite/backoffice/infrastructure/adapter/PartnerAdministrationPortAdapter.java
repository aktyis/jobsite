package org.jobsite.backoffice.infrastructure.adapter;

import java.util.Objects;
import java.util.Set;
import org.jobsite.backoffice.domain.model.PagedItems;
import org.jobsite.backoffice.domain.model.PartnerSummary;
import org.jobsite.backoffice.domain.port.PartnerAdministrationPort;
import org.jobsite.buildingblocks.contracts.Page;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.AdminId;
import org.jobsite.buildingblocks.sharedkernel.PartnerId;
import org.jobsite.partnerintegration.contracts.api.PartnerAdministrationApi;
import org.jobsite.partnerintegration.contracts.api.PartnerDirectoryReader;
import org.jobsite.partnerintegration.contracts.api.PartnerSummaryView;
import org.springframework.beans.factory.ObjectProvider;

/** BC-08 partner administration (package 9.2). */
public final class PartnerAdministrationPortAdapter implements PartnerAdministrationPort {

  private final ObjectProvider<PartnerAdministrationApi> api;
  private final ObjectProvider<PartnerDirectoryReader> directory;

  public PartnerAdministrationPortAdapter(
      ObjectProvider<PartnerAdministrationApi> api,
      ObjectProvider<PartnerDirectoryReader> directory) {
    this.api = Objects.requireNonNull(api, "api");
    this.directory = Objects.requireNonNull(directory, "directory");
  }

  private static final String OWNER = "partner-integration";

  @Override
  public Result<Void> approve(PartnerId id, AdminId admin) {
    return Upstream.call(OWNER, () -> Upstream.get(api).approve(id, admin));
  }

  @Override
  public Result<Void> setMoLRecommended(PartnerId id, AdminId admin, boolean recommended) {
    return Upstream.call(OWNER, () -> Upstream.get(api).setMoLRecommended(id, admin, recommended));
  }

  @Override
  public Result<Void> suspend(PartnerId id, AdminId admin, String reason) {
    return Upstream.call(OWNER, () -> Upstream.get(api).suspend(id, admin, reason));
  }

  @Override
  public Result<Void> reinstate(PartnerId id, AdminId admin) {
    return Upstream.call(OWNER, () -> Upstream.get(api).reinstate(id, admin));
  }

  @Override
  public Result<PagedItems<PartnerSummary>> list(Set<String> statuses, int page, int size) {
    return Upstream.read(
        OWNER,
        () -> {
          Page<PartnerSummaryView> found = Upstream.get(directory).list(statuses, page, size);
          return new PagedItems<>(
              found.items().stream()
                  .map(p ->
                      new PartnerSummary(
                          p.partnerId(),
                          p.organizationName(),
                          p.status(),
                          p.molRecommended(),
                          p.registeredAt()))
                  .toList(),
              found.totalItems());
        });
  }
}
