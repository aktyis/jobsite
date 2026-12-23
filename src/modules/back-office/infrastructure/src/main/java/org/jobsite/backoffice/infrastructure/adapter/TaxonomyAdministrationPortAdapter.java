package org.jobsite.backoffice.infrastructure.adapter;

import java.util.Objects;
import org.jobsite.backoffice.domain.port.TaxonomyAdministrationPort;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.AdminId;
import org.jobsite.buildingblocks.sharedkernel.TaxonomyVersion;
import org.jobsite.taxonomy.contracts.api.TaxonomyAdministration;
import org.springframework.beans.factory.ObjectProvider;

/** BC-03 taxonomy release (package 9.2). */
public final class TaxonomyAdministrationPortAdapter implements TaxonomyAdministrationPort {

  private final ObjectProvider<TaxonomyAdministration> api;

  public TaxonomyAdministrationPortAdapter(ObjectProvider<TaxonomyAdministration> api) {
    this.api = Objects.requireNonNull(api, "api");
  }

  @Override
  public Result<TaxonomyVersion> publishRelease(AdminId admin) {
    return Upstream.call("taxonomy", () -> Upstream.get(api).publishRelease(admin));
  }
}
