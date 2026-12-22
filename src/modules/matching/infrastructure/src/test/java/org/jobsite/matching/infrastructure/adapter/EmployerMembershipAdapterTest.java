package org.jobsite.matching.infrastructure.adapter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Optional;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.employer.contracts.api.EmployerMembershipReader;
import org.jobsite.employer.contracts.api.EmployerMembershipView;
import org.jobsite.matching.domain.port.EmployerMembership;
import org.jobsite.matching.domain.port.MembershipRole;
import org.junit.jupiter.api.Test;

class EmployerMembershipAdapterTest {

  private final EmployerMembershipReader reader = mock(EmployerMembershipReader.class);
  private final EmployerMembershipAdapter adapter =
      new EmployerMembershipAdapter(Beans.provider(EmployerMembershipReader.class, reader));
  private final UserAccountId user = new UserAccountId(UUID.randomUUID());
  private final EmployerId employer = new EmployerId(UUID.randomUUID());

  private void role(String role) {
    when(reader.findByUserAccountId(user))
        .thenReturn(Optional.of(new EmployerMembershipView(employer, user, role, "ACTIVE")));
  }

  @Test
  void ownerAndRecruiterAreMapped() {
    role("OWNER");
    assertThat(adapter.findByUserAccountId(user))
        .contains(new EmployerMembership(employer, MembershipRole.OWNER));
    role("RECRUITER");
    assertThat(adapter.findByUserAccountId(user))
        .contains(new EmployerMembership(employer, MembershipRole.RECRUITER));
  }

  @Test
  void anyOtherRoleIsNoMembership() {
    role("VIEWER");
    assertThat(adapter.findByUserAccountId(user)).isEmpty();
    role(null);
    assertThat(adapter.findByUserAccountId(user)).isEmpty();
  }

  @Test
  void aUserWithoutMembershipIsEmpty() {
    when(reader.findByUserAccountId(user)).thenReturn(Optional.empty());
    assertThat(adapter.findByUserAccountId(user)).isEmpty();
  }
}
