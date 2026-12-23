package org.jobsite.employer.application.command;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.buildingblocks.testing.MutableClock;
import org.jobsite.buildingblocks.testing.TestActors;
import org.jobsite.employer.domain.model.Employer;
import org.jobsite.employer.domain.model.MembershipRole;
import org.junit.jupiter.api.Test;

/** INV-17: write commands check membership of THAT employer plus role, before any port call. */
class MembershipAuthorizationTest {

  private final Fixtures.Employers employers = new Fixtures.Employers();
  private final Fixtures.Iam iam = new Fixtures.Iam();
  private final MutableClock clock = new MutableClock(Fixtures.T0);
  private final UserAccountId ownerA = new UserAccountId(UUID.randomUUID());
  private final UserAccountId ownerB = new UserAccountId(UUID.randomUUID());
  private final Employer a = employers.put(Fixtures.activeEmployer(ownerA, "C-A1"));
  private final Employer b = employers.put(Fixtures.activeEmployer(ownerB, "C-B1"));

  @Test
  void ownerOfAnotherEmployerCannotAddAMember() {
    UserAccountId newcomer = new UserAccountId(UUID.randomUUID());

    Result<Void> r =
        new AddMemberHandler(employers, iam, clock)
            .handle(
                new AddMemberCommand(
                    a.id(), newcomer, MembershipRole.OWNER, TestActors.employerOwner(ownerB)));

    assertThat(r.error().code()).isEqualTo("EMPLOYER_NOT_OWNER");
    assertThat(iam.calls).as("no IAM call before authorization").isEmpty();
    assertThat(a.membershipOf(newcomer)).isEmpty();
    assertThat(employers.saves).isZero();
  }

  @Test
  void ownerOfAnotherEmployerCannotRemoveAMember() {
    Result<Void> r =
        new RemoveMemberHandler(employers, iam, clock)
            .handle(new RemoveMemberCommand(a.id(), ownerA, TestActors.employerOwner(ownerB)));

    assertThat(r.error().code()).isEqualTo("EMPLOYER_NOT_OWNER");
    assertThat(iam.calls).isEmpty();
    assertThat(a.membershipOf(ownerA)).isPresent();
  }

  @Test
  void ownerOfThisEmployerAddsAfterTheIamGrant() {
    UserAccountId newcomer = new UserAccountId(UUID.randomUUID());

    Result<Void> r =
        new AddMemberHandler(employers, iam, clock)
            .handle(
                new AddMemberCommand(
                    a.id(), newcomer, MembershipRole.RECRUITER, TestActors.employerOwner(ownerA)));

    assertThat(r.isSuccess()).isTrue();
    assertThat(iam.calls).containsExactly("grant:RECRUITER");
    assertThat(a.membershipOf(newcomer)).isPresent();
    assertThat(b.membershipOf(newcomer)).isEmpty();
  }

  @Test
  void aRecruiterOfThisEmployerIsNotAnOwner() {
    UserAccountId recruiter = new UserAccountId(UUID.randomUUID());
    a.addMember(recruiter, MembershipRole.RECRUITER, ownerA, Fixtures.T0);

    Result<Void> r =
        new RemoveMemberHandler(employers, iam, clock)
            .handle(new RemoveMemberCommand(a.id(), ownerA, TestActors.employerOwner(recruiter)));

    assertThat(r.error().code()).isEqualTo("EMPLOYER_NOT_OWNER");
    assertThat(iam.calls).isEmpty();
  }

  @Test
  void theLastOwnerCannotBeRemovedAndIamIsNotCalled() {
    Result<Void> r =
        new RemoveMemberHandler(employers, iam, clock)
            .handle(new RemoveMemberCommand(a.id(), ownerA, TestActors.employerOwner(ownerA)));

    assertThat(r.error().code()).isEqualTo("EMPLOYER_LAST_OWNER");
    assertThat(iam.calls).isEmpty();
  }
}
