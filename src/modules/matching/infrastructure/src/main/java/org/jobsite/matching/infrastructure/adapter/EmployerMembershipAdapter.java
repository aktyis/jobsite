package org.jobsite.matching.infrastructure.adapter;

import java.util.Objects;
import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.employer.contracts.api.EmployerMembershipReader;
import org.jobsite.matching.domain.port.EmployerMembership;
import org.jobsite.matching.domain.port.EmployerMembershipPort;
import org.jobsite.matching.domain.port.MembershipRole;
import org.springframework.beans.factory.ObjectProvider;

/**
 * BC-05 {@code EmployerMembershipReader} as the {@link EmployerMembershipPort}. A user whose role
 * is neither OWNER nor RECRUITER is treated as no member. The upstream bean is resolved at call
 * time.
 */
public final class EmployerMembershipAdapter implements EmployerMembershipPort {

  private final ObjectProvider<EmployerMembershipReader> upstream;

  public EmployerMembershipAdapter(ObjectProvider<EmployerMembershipReader> upstream) {
    this.upstream = Objects.requireNonNull(upstream, "upstream");
  }

  @Override
  public Optional<EmployerMembership> findByUserAccountId(UserAccountId id) {
    return upstream
        .getObject()
        .findByUserAccountId(id)
        .flatMap(v -> role(v.role()).map(r -> new EmployerMembership(v.employerId(), r)));
  }

  static Optional<MembershipRole> role(String role) {
    if (role == null) {
      return Optional.empty();
    }
    return switch (role) {
      case "OWNER" -> Optional.of(MembershipRole.OWNER);
      case "RECRUITER" -> Optional.of(MembershipRole.RECRUITER);
      default -> Optional.empty();
    };
  }
}
