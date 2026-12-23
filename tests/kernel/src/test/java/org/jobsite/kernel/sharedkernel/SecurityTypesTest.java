package org.jobsite.kernel.sharedkernel;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.ActorType;
import org.jobsite.buildingblocks.sharedkernel.Role;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/** Foundations §5.2 security types, §3.7 roles (K-45). */
@Tag("KERNEL")
class SecurityTypesTest {

  private static final Set<Role> ADMINISTRATIVE =
      EnumSet.of(
          Role.ADMIN, Role.VERIFICATION_OFFICER, Role.CONTENT_EDITOR, Role.MATCHING_POLICY_OWNER);

  @Test
  @DisplayName(
      "T-KRN-90 K-45 Actor.guest() has roles {GUEST}, no user id, mfaVerified=false, type GUEST")
  void guest() {
    Actor guest = Actor.guest();

    assertThat(guest.roles()).containsExactly(Role.GUEST);
    assertThat(guest.userAccountId()).isNull();
    assertThat(guest.mfaVerified()).isFalse();
    assertThat(guest.type()).isEqualTo(ActorType.GUEST);
  }

  @Test
  @DisplayName("T-KRN-91 K-45 Actor.system() has no roles, no user id and type SYSTEM")
  void system() {
    Actor system = Actor.system();

    assertThat(system.roles()).isEmpty();
    assertThat(system.userAccountId()).isNull();
    assertThat(system.type()).isEqualTo(ActorType.SYSTEM);
  }

  @ParameterizedTest(name = "{0}")
  @EnumSource(Role.class)
  @DisplayName(
      "T-KRN-92 K-45 Role.isAdministrative() is true exactly for ADMIN, VERIFICATION_OFFICER, CONTENT_EDITOR, MATCHING_POLICY_OWNER")
  void isAdministrative(Role role) {
    assertThat(role.isAdministrative()).isEqualTo(ADMINISTRATIVE.contains(role));
  }

  @Test
  @DisplayName("T-KRN-93 K-45 Role is exactly the nine roles of Foundations §3.7")
  void nineRoles() {
    assertThat(Role.values())
        .containsExactlyInAnyOrder(
            Role.GUEST,
            Role.JOB_SEEKER,
            Role.EMPLOYER_OWNER,
            Role.EMPLOYER_RECRUITER,
            Role.ADMIN,
            Role.VERIFICATION_OFFICER,
            Role.CONTENT_EDITOR,
            Role.MATCHING_POLICY_OWNER,
            Role.PARTNER);
    assertThat(ActorType.values())
        .containsExactlyInAnyOrder(ActorType.USER, ActorType.GUEST, ActorType.SYSTEM);
  }

  @Test
  @DisplayName("T-KRN-94 K-45 hasRole and hasAnyRole reflect the actor's roles")
  void hasRoles() {
    Actor owner =
        new Actor(
            new UserAccountId(UUID.fromString("00000000-0000-0000-0000-00000000000a")),
            Set.of(Role.EMPLOYER_OWNER, Role.JOB_SEEKER),
            false,
            ActorType.USER);

    assertThat(owner.hasRole(Role.EMPLOYER_OWNER)).isTrue();
    assertThat(owner.hasRole(Role.ADMIN)).isFalse();
    assertThat(owner.hasAnyRole(Role.ADMIN, Role.JOB_SEEKER)).isTrue();
    assertThat(owner.hasAnyRole(Role.ADMIN, Role.CONTENT_EDITOR)).isFalse();
    assertThat(owner.hasAnyRole()).isFalse();
    assertThat(Actor.guest().hasRole(Role.GUEST)).isTrue();
    assertThat(Actor.system().hasAnyRole(Role.values())).isFalse();
  }
}
