package org.jobsite.employer.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.employer.acceptance.support.FakeIdentityProvisioning.grant;
import static org.jobsite.employer.acceptance.support.FakeIdentityProvisioning.revoke;
import static org.jobsite.employer.acceptance.support.ResultAssertions.assertFailure;
import static org.jobsite.employer.acceptance.support.ResultAssertions.assertSuccess;

import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.ErrorKind;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.buildingblocks.testing.TestActors;
import org.jobsite.employer.acceptance.support.Codes;
import org.jobsite.employer.acceptance.support.EmployerHarness;
import org.jobsite.employer.acceptance.support.EmployerHarness.Registered;
import org.jobsite.employer.application.command.AddMemberCommand;
import org.jobsite.employer.application.command.RemoveMemberCommand;
import org.jobsite.employer.domain.model.MembershipRole;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Slice S6 — AddMember / RemoveMember with IAM role alignment (INV-05, INV-06, INV-17).
 *
 * <p>The fake repository is not rolled back (K-41), so "no membership after a failed save" is
 * asserted at level I (T-BC05-I07); here the result and the compensation are asserted.
 */
@Tag("BC-05")
class MembershipManagementAcceptanceTest {

  private final EmployerHarness h = new EmployerHarness();

  private Result<Void> add(Registered r, UserAccountId u, MembershipRole role) {
    return h.bus.send(new AddMemberCommand(r.employerId(), u, role, r.ownerActor()));
  }

  private Result<Void> remove(Registered r, UserAccountId u) {
    return h.bus.send(new RemoveMemberCommand(r.employerId(), u, r.ownerActor()));
  }

  @Test
  @DisplayName(
      "T-BC05-A22 AC-BC05-31 the OWNER adds U as RECRUITER: IAM grantEmployerRole(U, RECRUITER) first, then the membership is saved")
  void addRecruiter() {
    Registered r = h.givenActive("C-1001");
    UserAccountId u = h.newUser();

    assertSuccess(add(r, u, MembershipRole.RECRUITER));

    assertThat(h.iam.calls("grant")).containsExactly(grant(u, MembershipRole.RECRUITER));
    assertThat(h.iam.calls("revoke")).isEmpty();
    assertThat(h.membershipReader.isMember(u, r.employerId())).isTrue();
    assertThat(h.membershipReader.findByUserAccountId(u).orElseThrow().role())
        .isEqualTo("RECRUITER");
  }

  @Test
  @DisplayName("AC-BC05-31 adding a second OWNER grants EMPLOYER_OWNER (role OWNER) in IAM")
  void addOwner() {
    Registered r = h.givenActive("C-1002");
    UserAccountId u = h.newUser();

    assertSuccess(add(r, u, MembershipRole.OWNER));

    assertThat(h.iam.calls("grant")).containsExactly(grant(u, MembershipRole.OWNER));
    assertThat(h.membershipReader.isOwner(u, r.employerId())).isTrue();
  }

  @Test
  @DisplayName(
      "T-BC05-A12 AC-BC05-24 a user already member of E1 cannot be added to E2: EMPLOYER_USER_ALREADY_MEMBER (CONFLICT); IAM not called")
  void userAlreadyMember() {
    Registered e1 = h.givenActive("C-2001");
    Registered e2 = h.givenActive("C-2002");
    UserAccountId u = h.givenMember(e1, MembershipRole.RECRUITER);
    int grants = h.iam.calls("grant").size();

    assertFailure(
        add(e2, u, MembershipRole.RECRUITER), Codes.USER_ALREADY_MEMBER, ErrorKind.CONFLICT);
    assertFailure(add(e2, e1.owner(), MembershipRole.OWNER), Codes.USER_ALREADY_MEMBER);

    assertThat(h.iam.calls("grant")).hasSize(grants);
    assertThat(h.membershipReader.isMember(u, e2.employerId())).isFalse();
  }

  @Test
  @DisplayName(
      "T-BC05-A23 AC-BC05-31 IAM grant OK, the repository save fails -> the save error is returned and revokeEmployerRole(U, RECRUITER) compensates (grant then revoke)")
  void addSaveFailureCompensates() {
    Registered r = h.givenActive("C-3001");
    UserAccountId u = h.newUser();
    h.employers.failNextSave(
        Error.conflict(Codes.USER_ALREADY_MEMBER, "employer_membership primary key race"));

    Result<Void> result = add(r, u, MembershipRole.RECRUITER);

    assertFailure(result, Codes.USER_ALREADY_MEMBER);
    assertThat(h.iam.calls())
        .containsSubsequence(
            grant(u, MembershipRole.RECRUITER), revoke(u, MembershipRole.RECRUITER));
    assertThat(h.iam.calls("revoke")).containsExactly(revoke(u, MembershipRole.RECRUITER));
  }

  @Test
  @DisplayName(
      "T-BC05-A24 IAM refuses the role (seeker account, mapped to EMPLOYER_MEMBER_NOT_ELIGIBLE) -> EMPLOYER_MEMBER_NOT_ELIGIBLE; nothing saved")
  void memberNotEligible() {
    Registered r = h.givenActive("C-4001");
    UserAccountId u = h.newUser();
    h.iam.failGrants(Error.validation(Codes.MEMBER_NOT_ELIGIBLE, "seeker account"));

    assertFailure(add(r, u, MembershipRole.RECRUITER), Codes.MEMBER_NOT_ELIGIBLE);

    assertThat(h.membershipReader.isMember(u, r.employerId())).isFalse();
    assertThat(h.iam.calls("revoke")).isEmpty();
  }

  @Test
  @DisplayName(
      "AC-BC05-31 IAM failures EMPLOYER_USER_ACCOUNT_NOT_FOUND / EMPLOYER_IDENTITY_UNAVAILABLE pass through; nothing saved")
  void identityFailuresPassThrough() {
    Registered r = h.givenActive("C-4002");
    UserAccountId u = h.newUser();

    h.iam.failGrants(Error.notFound(Codes.USER_ACCOUNT_NOT_FOUND, "unknown"));
    assertFailure(add(r, u, MembershipRole.RECRUITER), Codes.USER_ACCOUNT_NOT_FOUND);
    h.iam.failGrants(Error.unavailable(Codes.IDENTITY_UNAVAILABLE, "down"));
    assertFailure(add(r, u, MembershipRole.RECRUITER), Codes.IDENTITY_UNAVAILABLE);

    assertThat(h.membershipReader.isMember(u, r.employerId())).isFalse();
  }

  @Test
  @DisplayName(
      "T-BC05-A25 AC-BC05-31 remove member R1: revokeEmployerRole(R1, RECRUITER), then the membership is gone")
  void removeMember() {
    Registered r = h.givenActive("C-5001");
    UserAccountId r1 = h.givenMember(r, MembershipRole.RECRUITER);

    assertSuccess(remove(r, r1));

    assertThat(h.iam.calls("revoke")).containsExactly(revoke(r1, MembershipRole.RECRUITER));
    assertThat(h.membershipReader.isMember(r1, r.employerId())).isFalse();
    assertThat(h.membershipReader.memberUserAccountIds(r.employerId())).containsExactly(r.owner());
  }

  @Test
  @DisplayName(
      "T-BC05-A25 AC-BC05-31 remove member, the save fails -> error returned and grantEmployerRole(R1, RECRUITER) compensates after the revoke")
  void removeSaveFailureCompensates() {
    Registered r = h.givenActive("C-5002");
    UserAccountId r1 = h.givenMember(r, MembershipRole.RECRUITER);
    h.employers.failNextSave(Error.unavailable("EMPLOYER_PERSISTENCE_TEST_FAILURE", "save failed"));

    Result<Void> result = remove(r, r1);

    assertThat(result.isFailure()).isTrue();
    assertThat(h.iam.calls())
        .endsWith(revoke(r1, MembershipRole.RECRUITER), grant(r1, MembershipRole.RECRUITER));
  }

  @Test
  @DisplayName(
      "AC-BC05-24 INV-05 the last OWNER cannot be removed (EMPLOYER_LAST_OWNER, IAM not called); with two owners one can be removed")
  void lastOwner() {
    Registered r = h.givenActive("C-6001");

    assertFailure(remove(r, r.owner()), Codes.LAST_OWNER, ErrorKind.INVALID_STATE);
    assertThat(h.iam.calls("revoke")).isEmpty();

    UserAccountId o2 = h.givenMember(r, MembershipRole.OWNER);
    assertSuccess(remove(r, o2));
    assertThat(h.membershipReader.isOwner(o2, r.employerId())).isFalse();
  }

  @Test
  @DisplayName(
      "package §12 removing a non-member -> EMPLOYER_NOT_MEMBER (NOT_FOUND); IAM not called")
  void removeNonMember() {
    Registered r = h.givenActive("C-6002");

    assertFailure(remove(r, h.newUser()), Codes.NOT_MEMBER, ErrorKind.NOT_FOUND);
    assertThat(h.iam.calls("revoke")).isEmpty();
  }

  @Test
  @DisplayName(
      "AC-BC05-32 INV-12 a RECRUITER cannot add or remove members (EMPLOYER_NOT_OWNER, FORBIDDEN); IAM not called")
  void recruiterCannotManageMembers() {
    Registered r = h.givenActive("C-7001");
    UserAccountId recruiter = h.givenMember(r, MembershipRole.RECRUITER);
    int calls = h.iam.calls().size();

    assertFailure(
        h.bus.send(
            new AddMemberCommand(
                r.employerId(),
                h.newUser(),
                MembershipRole.RECRUITER,
                TestActors.employerRecruiter(recruiter))),
        Codes.NOT_OWNER,
        ErrorKind.FORBIDDEN);
    assertFailure(
        h.bus.send(
            new RemoveMemberCommand(
                r.employerId(), r.owner(), TestActors.employerRecruiter(recruiter))),
        Codes.NOT_OWNER);
    assertThat(h.iam.calls()).hasSize(calls);
  }
}
