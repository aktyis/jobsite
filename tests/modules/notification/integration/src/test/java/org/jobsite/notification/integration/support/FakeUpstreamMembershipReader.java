package org.jobsite.notification.integration.support;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.employer.contracts.api.EmployerMembershipReader;
import org.jobsite.employer.contracts.api.EmployerMembershipView;

/** Fake of the BC-05 {@link EmployerMembershipReader} contract; static state, OWNER first. */
public final class FakeUpstreamMembershipReader implements EmployerMembershipReader {

  private static final Map<UserAccountId, EmployerMembershipView> MEMBERS =
      new ConcurrentHashMap<>();
  private static final AtomicBoolean DOWN = new AtomicBoolean();

  public static void reset() {
    MEMBERS.clear();
    DOWN.set(false);
  }

  public void add(UserAccountId user, EmployerId employer, String role) {
    MEMBERS.put(user, new EmployerMembershipView(employer, user, role, "ACTIVE"));
  }

  public void outage(boolean value) {
    DOWN.set(value);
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
    if (DOWN.get()) {
      throw new IllegalStateException("BC-05 is down (test)");
    }
    List<EmployerMembershipView> mine =
        MEMBERS.values().stream().filter(v -> v.employerId().equals(employerId)).toList();
    List<UserAccountId> ordered = new ArrayList<>();
    mine.stream()
        .filter(v -> "OWNER".equals(v.role()))
        .forEach(v -> ordered.add(v.userAccountId()));
    mine.stream()
        .filter(v -> !"OWNER".equals(v.role()))
        .forEach(v -> ordered.add(v.userAccountId()));
    return ordered;
  }
}
