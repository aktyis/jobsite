package org.jobsite.applicationtracking.infrastructure.adapter;

import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.jobsite.applicationtracking.domain.port.EmployerMembershipPort;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.employer.contracts.api.EmployerMembershipReader;
import org.jobsite.employer.contracts.api.EmployerMembershipView;
import org.springframework.beans.factory.ObjectProvider;

/**
 * BC-05 {@code EmployerMembershipReader} as the {@link EmployerMembershipPort}: a user whose role
 * is neither OWNER nor RECRUITER is no member; the employer status is ignored. The upstream bean is
 * resolved at call time.
 */
public final class EmployerMembershipPortAdapter implements EmployerMembershipPort {

  private static final Set<String> ROLES = Set.of("OWNER", "RECRUITER");

  private final ObjectProvider<EmployerMembershipReader> upstream;

  public EmployerMembershipPortAdapter(ObjectProvider<EmployerMembershipReader> upstream) {
    this.upstream = Objects.requireNonNull(upstream, "upstream");
  }

  @Override
  public boolean isMember(UserAccountId user, EmployerId employer) {
    return employerOf(user).filter(employer::equals).isPresent();
  }

  @Override
  public Optional<EmployerId> employerOf(UserAccountId user) {
    return upstream
        .getObject()
        .findByUserAccountId(user)
        .filter(v -> v.role() != null && ROLES.contains(v.role()))
        .map(EmployerMembershipView::employerId);
  }
}
