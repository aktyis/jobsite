package org.jobsite.applicationtracking.infrastructure.adapter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Optional;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.employer.contracts.api.EmployerMembershipReader;
import org.jobsite.employer.contracts.api.EmployerMembershipView;
import org.jobsite.employer.contracts.api.EmployerPublicProfile;
import org.jobsite.employer.contracts.api.EmployerPublicProfileReader;
import org.junit.jupiter.api.Test;

class EmployerAdaptersTest {

  private final EmployerMembershipReader members = mock(EmployerMembershipReader.class);
  private final EmployerPublicProfileReader profiles = mock(EmployerPublicProfileReader.class);
  private final EmployerMembershipPortAdapter membership =
      new EmployerMembershipPortAdapter(Beans.provider(EmployerMembershipReader.class, members));
  private final EmployerNamePortAdapter names =
      new EmployerNamePortAdapter(Beans.provider(EmployerPublicProfileReader.class, profiles));
  private final UserAccountId user = new UserAccountId(UUID.randomUUID());
  private final EmployerId employer = new EmployerId(UUID.randomUUID());

  private void role(String role) {
    when(members.findByUserAccountId(user))
        .thenReturn(Optional.of(new EmployerMembershipView(employer, user, role, "ACTIVE")));
  }

  @Test
  void ownerAndRecruiterAreMembers() {
    role("OWNER");
    assertThat(membership.employerOf(user)).contains(employer);
    assertThat(membership.isMember(user, employer)).isTrue();
    role("RECRUITER");
    assertThat(membership.employerOf(user)).contains(employer);
  }

  @Test
  void anotherEmployerIsNoMembership() {
    role("OWNER");
    assertThat(membership.isMember(user, new EmployerId(UUID.randomUUID()))).isFalse();
  }

  @Test
  void otherRolesAndNoMembershipAreEmpty() {
    role("VIEWER");
    assertThat(membership.employerOf(user)).isEmpty();
    role(null);
    assertThat(membership.employerOf(user)).isEmpty();
    when(members.findByUserAccountId(user)).thenReturn(Optional.empty());
    assertThat(membership.employerOf(user)).isEmpty();
    assertThat(membership.isMember(user, employer)).isFalse();
  }

  @Test
  void theNameComesFromThePublicProfile() {
    EmployerPublicProfile p =
        new EmployerPublicProfile(
            employer, "Acme", null, null, null, null, null, null, null, null, null, false,
            "ACTIVE");
    when(profiles.findPublicProfile(employer)).thenReturn(Optional.of(p));
    assertThat(names.findName(employer)).contains("Acme");
  }

  @Test
  void aMissingProfileOrAnOutageIsAnEmptyName() {
    when(profiles.findPublicProfile(employer)).thenReturn(Optional.empty());
    assertThat(names.findName(employer)).isEmpty();
    when(profiles.findPublicProfile(employer)).thenThrow(new IllegalStateException("down"));
    assertThat(names.findName(employer)).isEmpty();
  }

  @Test
  void aMembershipOutageIsAnUnavailableFailure() {
    when(members.findByUserAccountId(user)).thenThrow(new IllegalStateException("down"));

    org.assertj.core.api.Assertions.assertThatThrownBy(() -> membership.employerOf(user))
        .isInstanceOfSatisfying(
            org.jobsite.buildingblocks.infrastructure.web.ResultFailureException.class,
            e ->
                assertThat(e.error().code())
                    .isEqualTo(
                        org.jobsite.applicationtracking.domain.model.ApplicationTrackingErrors
                            .UPSTREAM_UNAVAILABLE));
    org.assertj.core.api.Assertions.assertThatThrownBy(() -> membership.isMember(user, employer))
        .isInstanceOf(org.jobsite.buildingblocks.infrastructure.web.ResultFailureException.class);
  }
}
