package org.jobsite.jobposting.infrastructure.adapter;

import java.util.Objects;
import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.employer.contracts.api.EmployerMembershipReader;
import org.jobsite.jobposting.domain.port.EmployerMembership;
import org.jobsite.jobposting.domain.port.EmployerMembershipPort;

/**
 * BC-05 membership as the {@link EmployerMembershipPort}; ignores the employer status (Q-BC07-P19).
 */
public final class EmployerMembershipAdapter implements EmployerMembershipPort {

  private final EmployerMembershipReader reader;

  public EmployerMembershipAdapter(EmployerMembershipReader reader) {
    this.reader = Objects.requireNonNull(reader, "reader");
  }

  @Override
  public Optional<EmployerMembership> findByUserAccountId(UserAccountId id) {
    return reader
        .findByUserAccountId(id)
        .map(m -> new EmployerMembership(m.employerId(), m.role()));
  }
}
