package org.jobsite.employer.integration;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.employer.application.command.AddMemberCommand;
import org.jobsite.employer.contracts.api.EmployerMembershipView;
import org.jobsite.employer.domain.model.MembershipRole;
import org.jobsite.employer.integration.support.EmployerIntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Slice S2 — EmployerMembershipReader against the database (Foundations §8.3). */
class MembershipReaderIT extends EmployerIntegrationTest {

  @Test
  @DisplayName(
      "T-BC05-I08 AC-BC05-24 AC-BC05-29 the reader on PostgreSQL returns (employerId, role, status) with typed IDs; memberUserAccountIds lists OWNERs first, then by addedAt")
  void readerAgainstDatabase() {
    Registered r = registerActive(newCompanyId());
    UserAccountId recruiter = new UserAccountId(UUID.randomUUID());
    UserAccountId owner2 = new UserAccountId(UUID.randomUUID());
    clock.advance(Duration.ofMinutes(1));
    assertSuccess(
        commands.send(
            new AddMemberCommand(
                r.employerId(), recruiter, MembershipRole.RECRUITER, r.ownerActor())));
    clock.advance(Duration.ofMinutes(1));
    assertSuccess(
        commands.send(
            new AddMemberCommand(r.employerId(), owner2, MembershipRole.OWNER, r.ownerActor())));

    assertThat(membershipReader.findByUserAccountId(recruiter))
        .contains(new EmployerMembershipView(r.employerId(), recruiter, "RECRUITER", "ACTIVE"));
    assertThat(membershipReader.isOwner(owner2, r.employerId())).isTrue();
    assertThat(membershipReader.isOwner(recruiter, r.employerId())).isFalse();
    assertThat(membershipReader.isMember(recruiter, r.employerId())).isTrue();
    assertThat(membershipReader.memberUserAccountIds(r.employerId()))
        .containsExactly(r.owner(), owner2, recruiter);
    assertThat(membershipReader.memberUserAccountIds(new EmployerId(UUID.randomUUID()))).isEmpty();
    assertThat(membershipReader.findByUserAccountId(new UserAccountId(UUID.randomUUID())))
        .isEmpty();
  }
}
