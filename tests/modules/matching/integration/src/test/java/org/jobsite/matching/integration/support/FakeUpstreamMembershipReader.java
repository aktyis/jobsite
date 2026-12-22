package org.jobsite.matching.integration.support;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.employer.contracts.api.EmployerMembershipReader;
import org.jobsite.employer.contracts.api.EmployerMembershipView;

/**
 * Fake of the BC-05 {@link EmployerMembershipReader} contract (thread-safe; tests add members). The
 * state is static, see {@link FakeUpstreamMatchingProfileReader}.
 */
public final class FakeUpstreamMembershipReader implements EmployerMembershipReader {

  private static final Map<UserAccountId, EmployerMembershipView> members =
      new ConcurrentHashMap<>();

  public void add(UserAccountId user, EmployerId employer, String role, String employerStatus) {
    members.put(user, new EmployerMembershipView(employer, user, role, employerStatus));
  }

  public void add(UserAccountId user, EmployerId employer, String role) {
    add(user, employer, role, "ACTIVE");
  }

  @Override
  public Optional<EmployerMembershipView> findByUserAccountId(UserAccountId userAccountId) {
    return Optional.ofNullable(members.get(userAccountId));
  }

  @Override
  public boolean isMember(UserAccountId userAccountId, EmployerId employerId) {
    EmployerMembershipView v = members.get(userAccountId);
    return v != null && v.employerId().equals(employerId);
  }

  @Override
  public boolean isOwner(UserAccountId userAccountId, EmployerId employerId) {
    EmployerMembershipView v = members.get(userAccountId);
    return v != null && v.employerId().equals(employerId) && "OWNER".equals(v.role());
  }

  @Override
  public List<UserAccountId> memberUserAccountIds(EmployerId employerId) {
    return members.values().stream()
        .filter(v -> v.employerId().equals(employerId))
        .map(EmployerMembershipView::userAccountId)
        .toList();
  }
}
