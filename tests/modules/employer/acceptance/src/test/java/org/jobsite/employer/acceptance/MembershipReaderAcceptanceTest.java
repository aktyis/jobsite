package org.jobsite.employer.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.employer.acceptance.support.ResultAssertions.assertSuccess;

import java.time.Duration;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.employer.acceptance.support.EmployerHarness;
import org.jobsite.employer.acceptance.support.EmployerHarness.Registered;
import org.jobsite.employer.contracts.api.EmployerMembershipView;
import org.jobsite.employer.domain.model.MembershipRole;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** Slice S2 — EmployerMembershipReader (package §9.3, Foundations §8.3). */
@Tag("BC-05")
class MembershipReaderAcceptanceTest {

  private final EmployerHarness h = new EmployerHarness();

  @Test
  @DisplayName(
      "T-BC05-A16 AC-BC05-24 a RECRUITER of E: isOwner false, isMember true; the OWNER: isOwner true; findByUserAccountId gives (E, user, role, employerStatus) with typed IDs; nobody belongs to another employer")
  void ownerAndMemberChecks() {
    Registered r = h.givenActive("C-1001");
    Registered other = h.givenActive("C-1002");
    UserAccountId recruiter = h.givenMember(r, MembershipRole.RECRUITER);

    assertThat(h.membershipReader.isOwner(recruiter, r.employerId())).isFalse();
    assertThat(h.membershipReader.isMember(recruiter, r.employerId())).isTrue();
    assertThat(h.membershipReader.isOwner(r.owner(), r.employerId())).isTrue();
    assertThat(h.membershipReader.isMember(r.owner(), other.employerId())).isFalse();
    assertThat(h.membershipReader.isOwner(r.owner(), other.employerId())).isFalse();
    assertThat(h.membershipReader.findByUserAccountId(recruiter))
        .contains(new EmployerMembershipView(r.employerId(), recruiter, "RECRUITER", "ACTIVE"));
    assertThat(h.membershipReader.findByUserAccountId(r.owner()))
        .contains(new EmployerMembershipView(r.employerId(), r.owner(), "OWNER", "ACTIVE"));
    assertThat(h.membershipReader.findByUserAccountId(h.newUser())).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC05-A19 AC-BC05-29 memberUserAccountIds: OWNER O1 (day 1), RECRUITER R1 (day 2), OWNER O2 (day 3) -> [O1, O2, R1]; same list once BANNED; unknown employer -> empty")
  void memberUserAccountIdsOrder() {
    Registered r = h.givenActive("C-2001");
    h.clock.advance(Duration.ofDays(1));
    UserAccountId r1 = h.givenMember(r, MembershipRole.RECRUITER);
    h.clock.advance(Duration.ofDays(1));
    UserAccountId o2 = h.givenMember(r, MembershipRole.OWNER);

    assertThat(h.membershipReader.memberUserAccountIds(r.employerId()))
        .containsExactly(r.owner(), o2, r1);

    assertSuccess(h.adminCommands.ban(r.employerId(), EmployerHarness.ADMIN, "fraud"));
    assertThat(h.membershipReader.memberUserAccountIds(r.employerId()))
        .containsExactly(r.owner(), o2, r1);
    assertThat(h.membershipReader.findByUserAccountId(r1).orElseThrow().employerStatus())
        .isEqualTo("BANNED");
    assertThat(h.membershipReader.memberUserAccountIds(new EmployerId(UUID.randomUUID())))
        .isEmpty();
  }
}
