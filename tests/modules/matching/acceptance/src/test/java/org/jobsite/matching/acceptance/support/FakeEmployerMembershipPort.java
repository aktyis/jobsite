package org.jobsite.matching.acceptance.support;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.matching.domain.port.EmployerMembership;
import org.jobsite.matching.domain.port.EmployerMembershipPort;
import org.jobsite.matching.domain.port.MembershipRole;

/** Port fake for BC-05: a user account is a member of at most one employer. */
public final class FakeEmployerMembershipPort implements EmployerMembershipPort {

  private final Map<UserAccountId, EmployerMembership> members = new HashMap<>();

  public void member(UserAccountId user, EmployerId employer, MembershipRole role) {
    members.put(user, new EmployerMembership(employer, role));
  }

  @Override
  public Optional<EmployerMembership> findByUserAccountId(UserAccountId id) {
    return Optional.ofNullable(members.get(id));
  }
}
