package org.jobsite.applicationtracking.domain.port;

import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;

/** BC-05: the employer's display name (best effort, display only). */
public interface EmployerNamePort {

  Optional<String> findName(EmployerId id);
}
