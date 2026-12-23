package org.jobsite.identityaccess.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.identityaccess.acceptance.support.IdentityHarness.ADMIN_ACCOUNT;
import static org.jobsite.identityaccess.acceptance.support.IdentityHarness.PASSWORD;
import static org.jobsite.identityaccess.acceptance.support.ResultAssertions.assertFailure;
import static org.jobsite.identityaccess.acceptance.support.ResultAssertions.assertSuccess;

import java.util.Set;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Role;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.buildingblocks.testing.TestActors;
import org.jobsite.identityaccess.acceptance.support.IdentityHarness;
import org.jobsite.identityaccess.acceptance.support.IdentityHarness.Staff;
import org.jobsite.identityaccess.application.query.GetCurrentSession;
import org.jobsite.identityaccess.application.query.SessionView;
import org.jobsite.identityaccess.domain.model.SessionId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Slice S6 — role assignment by ADMIN and employer-role grant/revoke for BC-05 (INV-BC01-11, 12,
 * 20; AC-27, 28, 29, 35; Q-BC01-P10, P11, P12).
 */
@Tag("BC-01")
class RolesAcceptanceTest {

  private static final UserAccountId OWNER =
      new UserAccountId(UUID.fromString("00000000-0000-4000-a000-00000000e001"));

  private final IdentityHarness iam = new IdentityHarness();

  private Set<Role> sessionRoles(SessionId sid) {
    Result<SessionView> view = iam.bus.ask(new GetCurrentSession(sid));
    return assertSuccess(view).roles();
  }

  @Test
  @DisplayName(
      "T-BC01-A22 AC-BC01-27 AC-BC01-28 AC-BC01-29 assignRole(staff, VERIFICATION_OFFICER, admin) shows in the open session at once and logs ROLE_ASSIGNED with the admin; revokeRole removes it and logs ROLE_REVOKED")
  void assignAndRevokeStaffRole() {
    Staff staff =
        iam.givenStaffWithSession(
            "editor@jobsite.ps", "+970599100100", Set.of(Role.CONTENT_EDITOR));

    assertSuccess(
        iam.identityAdministration.assignRole(
            staff.id(), Role.VERIFICATION_OFFICER, ADMIN_ACCOUNT));

    assertThat(sessionRoles(staff.sessionId()))
        .containsExactlyInAnyOrder(Role.CONTENT_EDITOR, Role.VERIFICATION_OFFICER);
    assertThat(iam.accessLogOf(staff.id()))
        .filteredOn(e -> e.eventType().equals("ROLE_ASSIGNED"))
        .singleElement()
        .satisfies(e -> assertThat(e.actorId()).isEqualTo(ADMIN_ACCOUNT));

    assertSuccess(
        iam.identityAdministration.revokeRole(
            staff.id(), Role.VERIFICATION_OFFICER, ADMIN_ACCOUNT));

    assertThat(sessionRoles(staff.sessionId())).containsExactly(Role.CONTENT_EDITOR);
    assertThat(iam.accessLogOf(staff.id()))
        .filteredOn(e -> e.eventType().equals("ROLE_REVOKED"))
        .singleElement()
        .satisfies(e -> assertThat(e.actorId()).isEqualTo(ADMIN_ACCOUNT));
  }

  @Test
  @DisplayName(
      "AC-BC01-27 INV-BC01-12 invalid combinations return IDENTITY_ACCESS_ROLE_NOT_ASSIGNABLE: administrative role on a SEEKER, JOB_SEEKER or employer role on STAFF; unknown account → IDENTITY_ACCESS_ACCOUNT_NOT_FOUND")
  void assignRoleErrors() {
    UserAccountId seeker = iam.givenActiveSeeker("lina@example.ps", "+970599000111");
    Staff staff =
        iam.givenStaffWithSession(
            "editor@jobsite.ps", "+970599100100", Set.of(Role.CONTENT_EDITOR));

    assertFailure(
        iam.identityAdministration.assignRole(seeker, Role.ADMIN, ADMIN_ACCOUNT),
        "IDENTITY_ACCESS_ROLE_NOT_ASSIGNABLE");
    assertFailure(
        iam.identityAdministration.assignRole(staff.id(), Role.JOB_SEEKER, ADMIN_ACCOUNT),
        "IDENTITY_ACCESS_ROLE_NOT_ASSIGNABLE");
    assertFailure(
        iam.identityAdministration.assignRole(staff.id(), Role.EMPLOYER_OWNER, ADMIN_ACCOUNT),
        "IDENTITY_ACCESS_ROLE_NOT_ASSIGNABLE");
    assertFailure(
        iam.identityAdministration.assignRole(
            IdentityHarness.unknownAccount(), Role.CONTENT_EDITOR, ADMIN_ACCOUNT),
        "IDENTITY_ACCESS_ACCOUNT_NOT_FOUND");
    assertThat(iam.accessEventTypesOf(seeker)).doesNotContain("ROLE_ASSIGNED");
  }

  @Test
  @DisplayName("Q-BC01-P10 ADMIN may assign PARTNER to a STAFF account")
  void partnerOnStaff() {
    Staff staff =
        iam.givenStaffWithSession(
            "editor@jobsite.ps", "+970599100100", Set.of(Role.CONTENT_EDITOR));

    assertSuccess(iam.identityAdministration.assignRole(staff.id(), Role.PARTNER, ADMIN_ACCOUNT));

    assertThat(sessionRoles(staff.sessionId())).contains(Role.PARTNER);
  }

  @Test
  @DisplayName(
      "T-BC01-A31 AC-BC01-35 AC-BC01-28 grantEmployerRole(E, EMPLOYER_RECRUITER) by owner O adds the role (visible in E's session), revokeEmployerRole removes it; both logged with actorId = O")
  void grantAndRevokeEmployerRole() {
    UserAccountId e = iam.givenActiveEmployer("rec@example.ps", "+970599300300", null);
    SessionId sid = iam.givenSession("rec@example.ps", PASSWORD);
    assertThat(sessionRoles(sid)).isEmpty();
    iam.context.actAs(TestActors.employerOwner(OWNER));

    assertSuccess(iam.identityProvider.grantEmployerRole(e, Role.EMPLOYER_RECRUITER));
    assertThat(sessionRoles(sid)).containsExactly(Role.EMPLOYER_RECRUITER);

    assertSuccess(iam.identityProvider.revokeEmployerRole(e, Role.EMPLOYER_RECRUITER));
    assertThat(sessionRoles(sid)).isEmpty();

    assertThat(iam.accessLogOf(e))
        .filteredOn(
            x -> x.eventType().equals("ROLE_ASSIGNED") || x.eventType().equals("ROLE_REVOKED"))
        .hasSize(2)
        .allSatisfy(x -> assertThat(x.actorId()).isEqualTo(OWNER));
  }

  @Test
  @DisplayName(
      "T-BC01-A31 AC-BC01-35 INV-BC01-20 grantEmployerRole with a non-employer role or on a SEEKER account returns IDENTITY_ACCESS_ROLE_NOT_ASSIGNABLE")
  void grantEmployerRoleErrors() {
    UserAccountId e = iam.givenActiveEmployer("rec@example.ps", "+970599300300", null);
    UserAccountId seeker = iam.givenActiveSeeker("lina@example.ps", "+970599000111");
    iam.context.actAs(TestActors.employerOwner(OWNER));

    assertFailure(
        iam.identityProvider.grantEmployerRole(e, Role.ADMIN),
        "IDENTITY_ACCESS_ROLE_NOT_ASSIGNABLE");
    assertFailure(
        iam.identityProvider.grantEmployerRole(e, Role.JOB_SEEKER),
        "IDENTITY_ACCESS_ROLE_NOT_ASSIGNABLE");
    assertFailure(
        iam.identityProvider.grantEmployerRole(seeker, Role.EMPLOYER_RECRUITER),
        "IDENTITY_ACCESS_ROLE_NOT_ASSIGNABLE");
    assertFailure(
        iam.identityProvider.revokeEmployerRole(e, Role.ADMIN),
        "IDENTITY_ACCESS_ROLE_NOT_ASSIGNABLE");
    assertFailure(
        iam.identityProvider.grantEmployerRole(
            IdentityHarness.unknownAccount(), Role.EMPLOYER_RECRUITER),
        "IDENTITY_ACCESS_ACCOUNT_NOT_FOUND");
  }

  @Test
  @DisplayName(
      "Q-BC01-P12 U24 one employer role at a time: granting RECRUITER to an OWNER returns IDENTITY_ACCESS_ROLE_NOT_ASSIGNABLE; granting the role already held is a Success no-op")
  void oneEmployerRoleAtATime() {
    UserAccountId owner =
        iam.givenActiveEmployer("owner@example.ps", "+970599300301", Role.EMPLOYER_OWNER);
    SessionId sid = iam.givenSession("owner@example.ps", PASSWORD);

    assertFailure(
        iam.identityProvider.grantEmployerRole(owner, Role.EMPLOYER_RECRUITER),
        "IDENTITY_ACCESS_ROLE_NOT_ASSIGNABLE");
    assertSuccess(iam.identityProvider.grantEmployerRole(owner, Role.EMPLOYER_OWNER));

    assertThat(sessionRoles(sid)).containsExactly(Role.EMPLOYER_OWNER);
  }

  @Test
  @DisplayName(
      "Q-BC01-P11 revokeEmployerRole for a role the account does not hold is a Success no-op")
  void revokeNotHeld() {
    UserAccountId e = iam.givenActiveEmployer("rec@example.ps", "+970599300300", null);

    assertSuccess(iam.identityProvider.revokeEmployerRole(e, Role.EMPLOYER_RECRUITER));
    assertThat(iam.accessEventTypesOf(e)).doesNotContain("ROLE_REVOKED");
  }

  @Test
  @DisplayName(
      "§9.3 INV-BC01-20 grantEmployerRole on an EMPLOYER account that is not ACTIVE returns IDENTITY_ACCESS_INVALID_TRANSITION")
  void grantOnPendingEmployer() {
    Result<UserAccountId> created =
        iam.identityProvider.createUserAccount(
            new org.jobsite.identityaccess.contracts.api.CreateUserAccountRequest(
                org.jobsite.identityaccess.contracts.events.AccountType.EMPLOYER,
                null,
                "rec@example.ps",
                "+970599300300",
                PASSWORD.toCharArray(),
                org.jobsite.buildingblocks.sharedkernel.Language.EN));
    UserAccountId pending = assertSuccess(created);

    assertFailure(
        iam.identityProvider.grantEmployerRole(pending, Role.EMPLOYER_RECRUITER),
        "IDENTITY_ACCESS_INVALID_TRANSITION");
  }
}
