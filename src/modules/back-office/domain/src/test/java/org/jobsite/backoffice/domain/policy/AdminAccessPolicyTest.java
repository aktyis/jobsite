package org.jobsite.backoffice.domain.policy;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Set;
import java.util.UUID;
import org.jobsite.backoffice.domain.model.BackOfficeErrors;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.ActorType;
import org.jobsite.buildingblocks.sharedkernel.Role;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class AdminAccessPolicyTest {

  private static Actor user(Role role, boolean mfa) {
    return new Actor(new UserAccountId(UUID.randomUUID()), Set.of(role), mfa, ActorType.USER);
  }

  @Test
  @DisplayName("T-BC14-U10 MFA is checked before the role")
  void mfaFirst() {
    assertThat(
            AdminAccessPolicy.check(user(Role.ADMIN, false), AdminArea.ADMIN_ONLY).error().code())
        .isEqualTo(BackOfficeErrors.MFA_REQUIRED);
    assertThat(
            AdminAccessPolicy.check(user(Role.CONTENT_EDITOR, false), AdminArea.ADMIN_ONLY)
                .error()
                .code())
        .isEqualTo(BackOfficeErrors.MFA_REQUIRED);
  }

  @Test
  @DisplayName("T-BC14-U10 role per area")
  void rolePerArea() {
    assertThat(
            AdminAccessPolicy.check(user(Role.VERIFICATION_OFFICER, true), AdminArea.ADMIN_ONLY)
                .error()
                .code())
        .isEqualTo(BackOfficeErrors.FORBIDDEN);
    assertThat(
            AdminAccessPolicy.check(user(Role.VERIFICATION_OFFICER, true), AdminArea.VERIFICATION)
                .isFailure())
        .isFalse();
    assertThat(
            AdminAccessPolicy.check(
                    user(Role.MATCHING_POLICY_OWNER, true), AdminArea.MATCHING_POLICY)
                .isFailure())
        .isFalse();
    assertThat(
            AdminAccessPolicy.check(user(Role.MATCHING_POLICY_OWNER, true), AdminArea.VERIFICATION)
                .error()
                .code())
        .isEqualTo(BackOfficeErrors.FORBIDDEN);
    assertThat(
            AdminAccessPolicy.check(user(Role.CONTENT_EDITOR, true), AdminArea.MATCHING_POLICY)
                .error()
                .code())
        .isEqualTo(BackOfficeErrors.FORBIDDEN);
    assertThat(
            AdminAccessPolicy.check(user(Role.ADMIN, true), AdminArea.MATCHING_POLICY).isFailure())
        .isFalse();
    assertThat(AdminAccessPolicy.check(user(Role.ADMIN, true), AdminArea.VERIFICATION).isFailure())
        .isFalse();
  }

  @Test
  @DisplayName("a non-staff user and a missing actor are forbidden")
  void nonStaff() {
    assertThat(
            AdminAccessPolicy.check(user(Role.JOB_SEEKER, true), AdminArea.VERIFICATION)
                .error()
                .code())
        .isEqualTo(BackOfficeErrors.FORBIDDEN);
    assertThat(AdminAccessPolicy.check(null, AdminArea.VERIFICATION).error().code())
        .isEqualTo(BackOfficeErrors.FORBIDDEN);
    assertThat(AdminAccessPolicy.check(Actor.system(), AdminArea.ADMIN_ONLY).error().code())
        .isEqualTo(BackOfficeErrors.FORBIDDEN);
  }
}
