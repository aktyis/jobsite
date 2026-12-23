package org.jobsite.employer.integration;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.ErrorKind;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.Role;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.employer.domain.model.MembershipRole;
import org.jobsite.employer.infrastructure.adapter.IdentityProvisioningAdapter;
import org.jobsite.employer.integration.support.FakeIdentityProvider;
import org.jobsite.identityaccess.contracts.api.CreateUserAccountRequest;
import org.jobsite.identityaccess.contracts.events.AccountType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.orm.ObjectOptimisticLockingFailureException;

/**
 * Contract mapping of {@code IdentityProvisioningAdapter} onto the BC-01 {@code IdentityProvider}
 * (package §9.2, XR-13, CX-01; Q-BC05-P11: the A01/A24 parts that a port fake cannot see).
 */
@Tag("BC-05")
class IdentityProvisioningAdapterTest {

  private final FakeIdentityProvider idp = new FakeIdentityProvider();
  private final IdentityProvisioningAdapter adapter = new IdentityProvisioningAdapter(idp);

  @Test
  @DisplayName(
      "T-BC05-A01 AC-BC05-05 createEmployerOwnerAccount calls createUserAccount with AccountType.EMPLOYER, Role.EMPLOYER_OWNER and the given contact, password and language")
  void createOwnerAccount() {
    Result<UserAccountId> r =
        adapter.createEmployerOwnerAccount(
            "owner@acme.test", "+970599000001", "Passw0rd!".toCharArray(), Language.AR);

    assertThat(r.isSuccess()).isTrue();
    CreateUserAccountRequest req = idp.createRequests().get(0);
    assertThat(req.accountType()).isEqualTo(AccountType.EMPLOYER);
    assertThat(req.initialRole()).isEqualTo(Role.EMPLOYER_OWNER);
    assertThat(req.email()).isEqualTo("owner@acme.test");
    assertThat(req.mobile()).isEqualTo("+970599000001");
    assertThat(req.preferredLanguage()).isEqualTo(Language.AR);
  }

  @ParameterizedTest
  @CsvSource({
    "IDENTITY_ACCESS_PASSWORD_POLICY_VIOLATION, EMPLOYER_PASSWORD_POLICY",
    "IDENTITY_ACCESS_EMAIL_TAKEN, EMPLOYER_EMAIL_TAKEN",
    "IDENTITY_ACCESS_MOBILE_TAKEN, EMPLOYER_MOBILE_TAKEN",
    "IDENTITY_ACCESS_INVALID_MOBILE, EMPLOYER_INVALID_MOBILE",
    "IDENTITY_ACCESS_PROVIDER_UNAVAILABLE, EMPLOYER_IDENTITY_UNAVAILABLE"
  })
  @DisplayName("package §9.2 createUserAccount error mapping BC-01 code -> EMPLOYER_ code")
  void createErrorMapping(String upstream, String expected) {
    idp.failCreate(new Error(upstream, "upstream", ErrorKind.CONFLICT));

    Result<UserAccountId> r =
        adapter.createEmployerOwnerAccount(
            "o@acme.test", "+970599000002", "Passw0rd!".toCharArray(), Language.EN);

    assertThat(r.isFailure()).isTrue();
    assertThat(r.error().code()).isEqualTo(expected);
  }

  @Test
  @DisplayName(
      "AC-BC05-31 XR-13 grant/revoke map MembershipRole OWNER/RECRUITER to Role.EMPLOYER_OWNER/EMPLOYER_RECRUITER; deleteUnactivatedAccount passes through")
  void roleMapping() {
    UserAccountId u = new UserAccountId(UUID.randomUUID());

    assertThat(adapter.grantEmployerRole(u, MembershipRole.OWNER).isSuccess()).isTrue();
    assertThat(adapter.grantEmployerRole(u, MembershipRole.RECRUITER).isSuccess()).isTrue();
    assertThat(adapter.revokeEmployerRole(u, MembershipRole.RECRUITER).isSuccess()).isTrue();
    assertThat(adapter.deleteUnactivatedAccount(u).isSuccess()).isTrue();

    assertThat(idp.calls())
        .containsExactly(
            "grant:" + u.value() + ":EMPLOYER_OWNER",
            "grant:" + u.value() + ":EMPLOYER_RECRUITER",
            "revoke:" + u.value() + ":EMPLOYER_RECRUITER",
            "delete:" + u.value());
  }

  @ParameterizedTest
  @CsvSource({
    "IDENTITY_ACCESS_ROLE_NOT_ASSIGNABLE, EMPLOYER_MEMBER_NOT_ELIGIBLE",
    "IDENTITY_ACCESS_ACCOUNT_NOT_FOUND, EMPLOYER_USER_ACCOUNT_NOT_FOUND",
    "IDENTITY_ACCESS_PROVIDER_UNAVAILABLE, EMPLOYER_IDENTITY_UNAVAILABLE"
  })
  @DisplayName(
      "T-BC05-A24 package §9.2 grantEmployerRole error mapping BC-01 code -> EMPLOYER_ code")
  void grantErrorMapping(String upstream, String expected) {
    idp.failGrant(new Error(upstream, "upstream", ErrorKind.VALIDATION));

    Result<Void> r =
        adapter.grantEmployerRole(new UserAccountId(UUID.randomUUID()), MembershipRole.RECRUITER);

    assertThat(r.isFailure()).isTrue();
    assertThat(r.error().code()).isEqualTo(expected);
  }

  @Test
  @DisplayName(
      "Q-BC05-P06 P3-BC01-R5 a lost role race in BC-01 (ObjectOptimisticLockingFailureException) becomes EMPLOYER_IDENTITY_UNAVAILABLE (UNAVAILABLE) for grant and revoke, not an exception")
  void lostRaceMapped() {
    UserAccountId u = new UserAccountId(UUID.randomUUID());
    idp.throwOnGrant(new ObjectOptimisticLockingFailureException("lost race", null));
    idp.throwOnRevoke(new ObjectOptimisticLockingFailureException("lost race", null));

    Result<Void> grant = adapter.grantEmployerRole(u, MembershipRole.RECRUITER);
    Result<Void> revoke = adapter.revokeEmployerRole(u, MembershipRole.RECRUITER);

    assertThat(grant.isFailure()).isTrue();
    assertThat(grant.error().code()).isEqualTo("EMPLOYER_IDENTITY_UNAVAILABLE");
    assertThat(grant.error().kind()).isEqualTo(ErrorKind.UNAVAILABLE);
    assertThat(revoke.isFailure()).isTrue();
    assertThat(revoke.error().code()).isEqualTo("EMPLOYER_IDENTITY_UNAVAILABLE");
  }
}
