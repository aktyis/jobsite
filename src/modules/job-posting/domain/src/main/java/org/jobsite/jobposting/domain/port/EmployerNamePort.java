package org.jobsite.jobposting.domain.port;

import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;

/** Port over the BC-05 public profile: the company name for the JSON-LD hiring organisation. */
public interface EmployerNamePort {
  Optional<String> findCompanyName(EmployerId id);
}
