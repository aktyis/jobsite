package org.jobsite.jobdiscovery.domain.port;

import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.jobdiscovery.domain.model.EmployerListingInfo;

/** BC-05 public profile of an employer. */
public interface EmployerPublicProfilePort {

  Optional<EmployerListingInfo> findById(EmployerId id);
}
