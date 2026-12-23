package org.jobsite.backoffice.domain.port;

import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.AdminId;
import org.jobsite.buildingblocks.sharedkernel.TaxonomyVersion;

/** BC-03 taxonomy release. */
public interface TaxonomyAdministrationPort {

  Result<TaxonomyVersion> publishRelease(AdminId admin);
}
