package org.jobsite.applicationtracking.integration.support;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.employer.contracts.api.EmployerMembershipReader;
import org.jobsite.employer.contracts.api.EmployerMembershipView;

/** Fake of the BC-05 {@link EmployerMembershipReader} contract; static state, see BC-07 fake. */
public final class FakeUpstreamMembershipReader implements EmployerMembershipReader {

  private static final Map<UserAccountId, EmployerMembershipView> MEMBERS =
      new ConcurrentHashMap<>();

  public static void reset() {
    MEMBERS.clear();
  }

  public void add(UserAccountId user, EmployerId employer, String role) {
    MEMBERS.put(user, new EmployerMembershipView(employer, user, role, "ACTIVE"));
  }

  @Override
  public Optional<EmployerMembershipView> findByUserAccountId(UserAccountId userAccountId) {
    return Optional.ofNullable(MEMBERS.get(userAccountId));
  }

  @Override
  public boolean isMember(UserAccountId userAccountId, EmployerId employerId) {
    EmployerMembershipView v = MEMBERS.get(userAccountId);
    return v != null && v.employerId().equals(employerId);
  }

  @Override
  public boolean isOwner(UserAccountId userAccountId, EmployerId employerId) {
    EmployerMembershipView v = MEMBERS.get(userAccountId);
    return v != null && v.employerId().equals(employerId) && "OWNER".equals(v.role());
  }

  @Override
  public List<UserAccountId> memberUserAccountIds(EmployerId employerId) {
    return MEMBERS.values().stream()
        .filter(v -> v.employerId().equals(employerId))
        .map(EmployerMembershipView::userAccountId)
        .toList();
  }
}
