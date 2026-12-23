package org.jobsite.matching.domain.port;

import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;

/** BC-05 membership lookup; empty means the user is not a member of an employer. */
public interface EmployerMembershipPort {

  Optional<EmployerMembership> findByUserAccountId(UserAccountId id);
}
