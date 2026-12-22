package org.jobsite.jobposting.integration.adapter;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.jobposting.domain.port.EmployerMembership;
import org.jobsite.jobposting.infrastructure.adapter.EmployerMembershipAdapter;
import org.jobsite.jobposting.infrastructure.adapter.EmployerNameAdapter;
import org.jobsite.jobposting.integration.support.FakeUpstreamMembershipReader;
import org.jobsite.jobposting.integration.support.FakeUpstreamProfileReader;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** §9.2 adapters to BC-05, against fakes of the frozen BC-05 contracts (Q-BC05-P11 pattern). */
@Tag("BC-07")
class EmployerAdaptersTest {

  private final FakeUpstreamMembershipReader memberships = new FakeUpstreamMembershipReader();
  private final FakeUpstreamProfileReader profiles = new FakeUpstreamProfileReader();

  @Test
  @DisplayName(
      "XR-19 G-XQ-34 Q-BC07-P19 EmployerMembershipAdapter maps EmployerMembershipView to EmployerMembership(employerId, role) for OWNER and RECRUITER, ignores employerStatus, and returns empty for a non-member")
  void membership() {
    EmployerId e = new EmployerId(UUID.randomUUID());
    UserAccountId owner = new UserAccountId(UUID.randomUUID());
    UserAccountId recruiter = new UserAccountId(UUID.randomUUID());
    memberships.add(owner, e, "OWNER", "ACTIVE");
    memberships.add(recruiter, e, "RECRUITER", "BANNED");
    EmployerMembershipAdapter adapter = new EmployerMembershipAdapter(memberships);

    assertThat(adapter.findByUserAccountId(owner)).contains(new EmployerMembership(e, "OWNER"));
    assertThat(adapter.findByUserAccountId(recruiter))
        .contains(new EmployerMembership(e, "RECRUITER"));
    assertThat(adapter.findByUserAccountId(new UserAccountId(UUID.randomUUID()))).isEmpty();
  }

  @Test
  @DisplayName(
      "§9.2 EmployerNameAdapter returns the public profile name of the employer, empty when BC-05 has no profile")
  void companyName() {
    EmployerId e = new EmployerId(UUID.randomUUID());
    profiles.name(e, "Acme Trading");
    EmployerNameAdapter adapter = new EmployerNameAdapter(profiles);

    assertThat(adapter.findCompanyName(e)).contains("Acme Trading");
    assertThat(adapter.findCompanyName(new EmployerId(UUID.randomUUID()))).isEmpty();
  }
}
