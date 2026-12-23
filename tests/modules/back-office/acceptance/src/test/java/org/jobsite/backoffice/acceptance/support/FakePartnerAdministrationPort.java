package org.jobsite.backoffice.acceptance.support;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.jobsite.backoffice.domain.model.PagedItems;
import org.jobsite.backoffice.domain.model.PartnerSummary;
import org.jobsite.backoffice.domain.port.PartnerAdministrationPort;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.AdminId;
import org.jobsite.buildingblocks.sharedkernel.PartnerId;

/** BC-08 administration API and directory reader as seen by BC-14. */
public final class FakePartnerAdministrationPort extends FakePort
    implements PartnerAdministrationPort {

  private final List<PartnerSummary> partners = new ArrayList<>();

  FakePartnerAdministrationPort(CallLog log) {
    super("partnersAdmin", log);
  }

  public void partner(PartnerSummary summary) {
    partners.add(summary);
  }

  @Override
  public Result<Void> approve(PartnerId id, AdminId admin) {
    return call("approve", id, id, admin);
  }

  @Override
  public Result<Void> setMoLRecommended(PartnerId id, AdminId admin, boolean recommended) {
    return call("setMoLRecommended", id, id, admin, recommended);
  }

  @Override
  public Result<Void> suspend(PartnerId id, AdminId admin, String reason) {
    return call("suspend", id, id, admin, reason);
  }

  @Override
  public Result<Void> reinstate(PartnerId id, AdminId admin) {
    return call("reinstate", id, id, admin);
  }

  @Override
  public Result<PagedItems<PartnerSummary>> list(Set<String> statuses, int page, int size) {
    return call(
        "list",
        "*",
        () ->
            Slices.page(
                partners.stream()
                    .filter(p ->
                        statuses == null || statuses.isEmpty() || statuses.contains(p.status()))
                    .toList(),
                page,
                size),
        statuses,
        page,
        size);
  }
}
