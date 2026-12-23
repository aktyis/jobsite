package org.jobsite.jobposting.acceptance.support;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.jobposting.domain.port.EmployerMembership;
import org.jobsite.jobposting.domain.port.EmployerMembershipPort;

/**
 * Fake {@link EmployerMembershipPort} (plan S1): user account → (employer, role). Every lookup is
 * recorded, so a test can observe which account the handler resolved (T-BC07-A26) without a Mockito
 * verify.
 */
public final class FakeEmployerMembershipPort implements EmployerMembershipPort {

  private final Map<UserAccountId, EmployerMembership> members = new HashMap<>();
  private final List<UserAccountId> lookups = new ArrayList<>();

  @Override
  public synchronized Optional<EmployerMembership> findByUserAccountId(UserAccountId id) {
    lookups.add(id);
    return Optional.ofNullable(members.get(id));
  }

  public synchronized void add(UserAccountId user, EmployerId employer, String role) {
    members.put(
        Objects.requireNonNull(user),
        new EmployerMembership(Objects.requireNonNull(employer), role));
  }

  public synchronized void remove(UserAccountId user) {
    members.remove(user);
  }

  public synchronized List<UserAccountId> lookups() {
    return List.copyOf(lookups);
  }
}
