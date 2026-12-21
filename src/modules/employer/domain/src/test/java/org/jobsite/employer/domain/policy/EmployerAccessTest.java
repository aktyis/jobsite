package org.jobsite.employer.domain.policy;

import static org.assertj.core.api.Assertions.assertThat;

import org.jobsite.buildingblocks.domain.ErrorKind;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Role;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.employer.domain.model.Employer;
import org.jobsite.employer.domain.model.Employers;
import org.jobsite.employer.domain.model.MembershipRole;
import org.junit.jupiter.api.Test;

/** INV-17: authorization is membership of THAT employer plus role, never role alone. */
class EmployerAccessTest {

  private final UserAccountId ownerA = Employers.user();
  private final UserAccountId ownerB = Employers.user();
  private final Employer a = Employers.active(ownerA);
  private final Employer b = Employers.active(ownerB);

  @Test
  void ownerOfThisEmployerIsAllowed() {
    assertThat(
            EmployerAccess.requireOwner(a, Employers.actor(ownerA, Role.EMPLOYER_OWNER))
                .isSuccess())
        .isTrue();
  }

  @Test
  void ownerOfAnotherEmployerIsRefused() {
    Result<Void> r = EmployerAccess.requireOwner(a, Employers.actor(ownerB, Role.EMPLOYER_OWNER));

    assertThat(r.isFailure()).isTrue();
    assertThat(r.error().code()).isEqualTo("EMPLOYER_NOT_OWNER");
    assertThat(r.error().kind()).isEqualTo(ErrorKind.FORBIDDEN);
    assertThat(
            EmployerAccess.requireOwner(b, Employers.actor(ownerB, Role.EMPLOYER_OWNER))
                .isSuccess())
        .isTrue();
  }

  @Test
  void recruiterOfThisEmployerIsNotOwner() {
    UserAccountId recruiter = Employers.user();
    a.addMember(recruiter, MembershipRole.RECRUITER, ownerA, Employers.T0);

    Result<Void> r =
        EmployerAccess.requireOwner(a, Employers.actor(recruiter, Role.EMPLOYER_OWNER));

    assertThat(r.error().code()).isEqualTo("EMPLOYER_NOT_OWNER");
    assertThat(
            EmployerAccess.requireMember(a, Employers.actor(recruiter, Role.EMPLOYER_RECRUITER))
                .value()
                .role())
        .isEqualTo(MembershipRole.RECRUITER);
  }

  @Test
  void memberCheckRefusesAnotherEmployersOwnerWith403() {
    Result<?> r = EmployerAccess.requireMember(a, Employers.actor(ownerB, Role.EMPLOYER_OWNER));

    assertThat(r.error().code()).isEqualTo("EMPLOYER_NOT_MEMBER");
    assertThat(r.error().kind()).isEqualTo(ErrorKind.FORBIDDEN);
  }

  @Test
  void documentsReadableByThisOwnerAndStaffOnly() {
    UserAccountId staff = Employers.user();
    UserAccountId recruiter = Employers.user();
    a.addMember(recruiter, MembershipRole.RECRUITER, ownerA, Employers.T0);

    assertThat(
            EmployerAccess.requireDocumentReader(a, Employers.actor(ownerA, Role.EMPLOYER_OWNER))
                .isSuccess())
        .isTrue();
    assertThat(
            EmployerAccess.requireDocumentReader(a, Employers.actor(staff, Role.ADMIN)).isSuccess())
        .isTrue();
    assertThat(
            EmployerAccess.requireDocumentReader(
                    a, Employers.actor(staff, Role.VERIFICATION_OFFICER))
                .isSuccess())
        .isTrue();
    assertThat(
            EmployerAccess.requireDocumentReader(a, Employers.actor(ownerB, Role.EMPLOYER_OWNER))
                .error()
                .code())
        .isEqualTo("EMPLOYER_FORBIDDEN");
    assertThat(
            EmployerAccess.requireDocumentReader(
                    a, Employers.actor(recruiter, Role.EMPLOYER_RECRUITER))
                .error()
                .code())
        .isEqualTo("EMPLOYER_FORBIDDEN");
  }
}
