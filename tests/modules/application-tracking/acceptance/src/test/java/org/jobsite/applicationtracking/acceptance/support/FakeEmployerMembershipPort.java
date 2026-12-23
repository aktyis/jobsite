package org.jobsite.applicationtracking.acceptance.support;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import org.jobsite.applicationtracking.domain.port.EmployerMembershipPort;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;

/** Port fake for BC-05: a user account is a member of at most one employer. */
public final class FakeEmployerMembershipPort implements EmployerMembershipPort {

  private final Map<UserAccountId, EmployerId> members = new HashMap<>();

  public void member(UserAccountId user, EmployerId employer) {
    members.put(user, employer);
  }

  @Override
  public boolean isMember(UserAccountId user, EmployerId employer) {
    return employer.equals(members.get(user));
  }

  @Override
  public Optional<EmployerId> employerOf(UserAccountId user) {
    return Optional.ofNullable(members.get(user));
  }
}
