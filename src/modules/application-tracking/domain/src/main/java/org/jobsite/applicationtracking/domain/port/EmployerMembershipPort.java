package org.jobsite.applicationtracking.domain.port;

import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;

/** BC-05: which employer a user acts for. */
public interface EmployerMembershipPort {

  boolean isMember(UserAccountId user, EmployerId employer);

  Optional<EmployerId> employerOf(UserAccountId user);
}
