package org.jobsite.jobposting.domain.port;

import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;

/** Port over BC-05 membership (XR-19). */
public interface EmployerMembershipPort {
  Optional<EmployerMembership> findByUserAccountId(UserAccountId id);
}
