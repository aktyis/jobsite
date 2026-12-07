package org.jobsite.identityaccess.domain.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.Role;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.identityaccess.domain.model.AccountStatus;
import org.jobsite.identityaccess.domain.model.AccountType;
import org.jobsite.identityaccess.domain.model.EmailAddress;
import org.jobsite.identityaccess.domain.model.LoginIdentity;
import org.jobsite.identityaccess.domain.model.MobileNumber;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("BC-01")
class UserAccountFactoryTest {

  static final Instant T0 = Instant.parse("2026-12-03T10:00:00Z");
  static final UserAccountId ID = new UserAccountId(UUID.randomUUID());
  static final LoginIdentity IDENTITY =
      new LoginIdentity(new EmailAddress("a@b.ps"), new MobileNumber("+970599000111"));

  private static boolean ok(AccountType t, Set<Role> roles) {
    return UserAccountFactory.create(ID, t, IDENTITY, Language.AR, roles, T0).isSuccess();
  }

  @Test
  @DisplayName("INV-12 initial roles per account type")
  void initialRoles() {
    assertThat(ok(AccountType.SEEKER, Set.of(Role.JOB_SEEKER))).isTrue();
    assertThat(ok(AccountType.SEEKER, Set.of())).isFalse();
    assertThat(ok(AccountType.SEEKER, Set.of(Role.ADMIN))).isFalse();
    assertThat(ok(AccountType.EMPLOYER, Set.of())).isTrue();
    assertThat(ok(AccountType.EMPLOYER, null)).isTrue();
    assertThat(ok(AccountType.EMPLOYER, Set.of(Role.EMPLOYER_OWNER, Role.EMPLOYER_RECRUITER)))
        .isFalse();
    assertThat(ok(AccountType.STAFF, Set.of())).isFalse();
    assertThat(ok(AccountType.STAFF, Set.of(Role.ADMIN, Role.CONTENT_EDITOR))).isTrue();
    assertThat(ok(AccountType.STAFF, Set.of(Role.JOB_SEEKER))).isFalse();
    assertThat(
            UserAccountFactory.create(
                    ID, AccountType.STAFF, IDENTITY, Language.EN, Set.of(Role.ADMIN), T0)
                .value()
                .status())
        .isEqualTo(AccountStatus.ACTIVE);
    assertThat(
            UserAccountFactory.create(
                    ID, AccountType.SEEKER, IDENTITY, Language.EN, Set.of(Role.ADMIN), T0)
                .error()
                .code())
        .isEqualTo("IDENTITY_ACCESS_ROLE_NOT_ASSIGNABLE");
  }
}
