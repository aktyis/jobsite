package org.jobsite.employer.domain.model;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.DocumentId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.employer.domain.event.EmployerEvent;
import org.junit.jupiter.api.Test;

/** INV-03, INV-05, INV-14, #45 idempotency and the membership audit events (mutation audit T1). */
class EmployerTest {

  private final UserAccountId owner = Employers.user();
  private final UserAccountId recruiter = Employers.user();
  private final Instant now = Employers.T0.plusSeconds(60);

  private static void assertCode(Result<?> r, String code) {
    assertThat(r.isFailure()).isTrue();
    assertThat(r.error().code()).isEqualTo(code);
  }

  @Test
  void theLastOwnerCannotRemoveItselfWhileNonOwnersRemain() {
    Employer e = Employers.active(owner);
    e.addMember(recruiter, MembershipRole.RECRUITER, owner, now);

    assertCode(e.removableMember(owner), "EMPLOYER_LAST_OWNER");
    assertCode(e.removeMember(owner, owner, now), "EMPLOYER_LAST_OWNER");
    assertThat(e.membershipOf(owner)).isPresent();
    assertThat(e.removableMember(recruiter).value().role()).isEqualTo(MembershipRole.RECRUITER);
  }

  @Test
  void oneOfTwoOwnersCanBeRemoved() {
    UserAccountId second = Employers.user();
    Employer e = Employers.active(owner);
    e.addMember(second, MembershipRole.OWNER, owner, now);

    assertThat(e.removableMember(owner).isSuccess()).isTrue();
    assertThat(e.removeMember(owner, second, now).isSuccess()).isTrue();
    assertThat(e.membershipOf(owner)).isEmpty();
    assertCode(e.removableMember(second), "EMPLOYER_LAST_OWNER");
  }

  @Test
  void addAndRemoveRaiseTheMembershipAuditEvents() {
    Employer e = Employers.active(owner);

    assertThat(e.addMember(recruiter, MembershipRole.RECRUITER, owner, now).isSuccess()).isTrue();
    assertThat(e.pullDomainEvents())
        .containsExactly(
            new EmployerEvent.MemberAdded(e.id(), recruiter, MembershipRole.RECRUITER, owner, now));

    assertThat(e.removeMember(recruiter, owner, now).isSuccess()).isTrue();
    assertThat(e.pullDomainEvents())
        .containsExactly(
            new EmployerEvent.MemberRemoved(
                e.id(), recruiter, MembershipRole.RECRUITER, owner, now));
  }

  @Test
  void anExistingMemberCannotBeAddedAgain() {
    Employer e = Employers.active(owner);

    assertCode(
        e.addMember(owner, MembershipRole.RECRUITER, owner, now), "EMPLOYER_USER_ALREADY_MEMBER");
    assertThat(e.members()).hasSize(1);
    assertThat(e.domainEvents()).isEmpty();
  }

  @Test
  void activationIsIdempotentAndRefusedAfterDeactivationOrBan() {
    Employer e = Employers.active(owner);
    assertThat(e.activate(now).isSuccess()).isTrue();
    assertThat(e.domainEvents()).isEmpty();

    assertThat(e.deactivate("closed", now).isSuccess()).isTrue();
    e.pullDomainEvents();
    assertCode(e.activate(now), "EMPLOYER_INVALID_TRANSITION");
    assertThat(e.status()).isEqualTo(EmployerStatus.DEACTIVATED);

    Employer b = Employers.active(owner);
    b.ban("fraud", now);
    b.pullDomainEvents();
    assertCode(b.activate(now), "EMPLOYER_INVALID_TRANSITION");
    assertThat(b.status()).isEqualTo(EmployerStatus.BANNED);
    assertThat(b.domainEvents()).isEmpty();
  }

  @Test
  void aBannedEmployerIsNeverVerified() {
    Employer e = Employers.active(owner);
    e.ban("fraud", now);
    e.pullDomainEvents();

    assertCode(
        e.markVerified(
            VerificationMethod.MANUAL, new VerificationRequestId(UUID.randomUUID()), now),
        "EMPLOYER_NOT_ACTIVE");
    assertThat(e.verificationStatus()).isEqualTo(VerificationStatus.PENDING);
    assertThat(e.domainEvents()).isEmpty();
  }

  @Test
  void aRejectionNeverDowngradesAVerifiedEmployer() {
    Employer e = Employers.active(owner);
    VerificationRequestId r1 = new VerificationRequestId(UUID.randomUUID());
    e.markVerified(VerificationMethod.AUTO, r1, now);

    assertCode(
        e.markVerificationRejected(new VerificationRequestId(UUID.randomUUID())),
        "EMPLOYER_INVALID_TRANSITION");
    assertThat(e.verificationStatus()).isEqualTo(VerificationStatus.VERIFIED);
    assertThat(e.lastAppliedVerificationRequestId()).isEqualTo(r1);
  }

  @Test
  void theEleventhImageIsRefused() {
    Employer e = Employers.active(owner);
    for (int i = 0; i < Employer.MAX_IMAGES; i++) {
      assertThat(e.addImage(new DocumentId(UUID.randomUUID()), now).isSuccess()).isTrue();
    }
    e.pullDomainEvents();

    assertCode(e.addImage(new DocumentId(UUID.randomUUID()), now), "EMPLOYER_IMAGE_LIMIT");
    assertThat(e.images()).hasSize(Employer.MAX_IMAGES);
    assertThat(e.domainEvents()).isEmpty();
  }
}
