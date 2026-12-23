package org.jobsite.backoffice.acceptance.support;

import org.jobsite.backoffice.domain.port.TaxonomyAdministrationPort;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.AdminId;
import org.jobsite.buildingblocks.sharedkernel.TaxonomyVersion;

/** BC-02 {@code publishRelease} as seen by BC-14: publishes version 4. */
public final class FakeTaxonomyAdministrationPort extends FakePort
    implements TaxonomyAdministrationPort {

  public static final long VERSION = 4;

  FakeTaxonomyAdministrationPort(CallLog log) {
    super("taxonomy", log);
  }

  @Override
  public Result<TaxonomyVersion> publishRelease(AdminId admin) {
    return call("publishRelease", "*", () -> new TaxonomyVersion(VERSION), admin);
  }
}
