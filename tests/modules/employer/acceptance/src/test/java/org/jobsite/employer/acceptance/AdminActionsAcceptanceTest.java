package org.jobsite.employer.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.jobsite.employer.acceptance.support.EmployerHarness.ADMIN;
import static org.jobsite.employer.acceptance.support.EmployerHarness.OFFICER;
import static org.jobsite.employer.acceptance.support.ResultAssertions.assertFailure;
import static org.jobsite.employer.acceptance.support.ResultAssertions.assertSuccess;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.buildingblocks.contracts.Page;
import org.jobsite.buildingblocks.domain.ErrorKind;
import org.jobsite.employer.acceptance.support.Codes;
import org.jobsite.employer.acceptance.support.EmployerHarness;
import org.jobsite.employer.acceptance.support.EmployerHarness.Registered;
import org.jobsite.employer.application.query.CompanyProfileDto;
import org.jobsite.employer.application.query.GetCompanyProfileQuery;
import org.jobsite.employer.application.query.GetMyEmployerQuery;
import org.jobsite.employer.contracts.api.EmployerAccountSummary;
import org.jobsite.employer.contracts.events.EmployerDeactivated;
import org.jobsite.employer.contracts.events.EmployerReactivated;
import org.jobsite.employer.contracts.events.EmployerVerificationRevoked;
import org.jobsite.employer.domain.model.EmployerStatus;
import org.jobsite.employer.domain.model.VerificationStatus;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** Slice S9 — admin account actions, revocation, derived badge, admin search (BC-14 Java API). */
@Tag("BC-05")
class AdminActionsAcceptanceTest {

  private final EmployerHarness h = new EmployerHarness();

  private boolean badgeInReader(Registered r) {
    return h.publicProfileReader.findPublicProfile(r.employerId()).orElseThrow().verifiedBadge();
  }

  private boolean badgeInMyEmployer(Registered r) {
    return assertSuccess(h.bus.ask(new GetMyEmployerQuery(r.ownerActor()))).verifiedBadge();
  }

  @Test
  @DisplayName(
      "T-BC05-A11 AC-BC05-25 EmployerAdminCommands.deactivate: DEACTIVATED, #21d with the reason, the membership view shows the status")
  void deactivate() {
    Registered r = h.givenActive("C-1001");

    assertSuccess(h.adminCommands.deactivate(r.employerId(), ADMIN, "fraud suspicion"));

    assertThat(h.employer(r.employerId()).status()).isEqualTo(EmployerStatus.DEACTIVATED);
    assertThat(h.events(EmployerDeactivated.class, r.employerId()))
        .containsExactly(new EmployerDeactivated(r.employerId(), "fraud suspicion"));
    assertThat(h.membershipReader.findByUserAccountId(r.owner()).orElseThrow().employerStatus())
        .isEqualTo("DEACTIVATED");
  }

  @Test
  @DisplayName(
      "AC-BC05-25 ban: BANNED + #21d with the reason; blank reason -> EMPLOYER_REASON_REQUIRED; deactivate/ban outside ACTIVE -> EMPLOYER_INVALID_TRANSITION; no extra event")
  void banAndRefusals() {
    Registered r = h.givenActive("C-1002");
    assertFailure(
        h.adminCommands.ban(r.employerId(), ADMIN, " "),
        Codes.REASON_REQUIRED,
        ErrorKind.VALIDATION);
    assertFailure(h.adminCommands.deactivate(r.employerId(), ADMIN, ""), Codes.REASON_REQUIRED);

    assertSuccess(h.adminCommands.ban(r.employerId(), ADMIN, "spam"));

    assertThat(h.employer(r.employerId()).status()).isEqualTo(EmployerStatus.BANNED);
    assertThat(h.events(EmployerDeactivated.class, r.employerId()))
        .containsExactly(new EmployerDeactivated(r.employerId(), "spam"));
    assertFailure(
        h.adminCommands.deactivate(r.employerId(), ADMIN, "again"),
        Codes.INVALID_TRANSITION,
        ErrorKind.INVALID_STATE);
    Registered pending = h.givenRegistered("C-1003");
    assertFailure(h.adminCommands.ban(pending.employerId(), ADMIN, "x"), Codes.INVALID_TRANSITION);
    assertThat(h.events(EmployerDeactivated.class, r.employerId())).hasSize(1);
  }

  @Test
  @DisplayName(
      "T-BC05-A17 AC-BC05-17 AC-BC05-27 VERIFIED employer, revokeVerification(E, officer, \"fraud\"): REVOKED, #50 {E, fraud, revokedAt}, badge false in every read API")
  void revoke() {
    Registered r = h.givenVerified("C-2001");
    assertThat(badgeInReader(r)).isTrue();
    h.clock.advance(Duration.ofDays(2));
    Instant at = h.clock.instant();

    assertSuccess(h.adminCommands.revokeVerification(r.employerId(), OFFICER, "fraud"));

    assertThat(h.employer(r.employerId()).verificationStatus())
        .isEqualTo(VerificationStatus.REVOKED);
    assertThat(h.events(EmployerVerificationRevoked.class, r.employerId()))
        .containsExactly(new EmployerVerificationRevoked(r.employerId(), "fraud", at));
    assertThat(badgeInReader(r)).isFalse();
    assertThat(badgeInMyEmployer(r)).isFalse();
    assertThat(
            assertSuccess(h.bus.ask(new GetCompanyProfileQuery(r.employerId())))
                .profile()
                .verifiedBadge())
        .isFalse();
  }

  @Test
  @DisplayName(
      "AC-BC05-27 INV-15 revokeVerification outside VERIFIED -> EMPLOYER_INVALID_TRANSITION; blank reason -> EMPLOYER_REASON_REQUIRED; an ADMIN account may revoke as acting staff")
  void revokeRefusals() {
    Registered pending = h.givenManualReview("C-2002");
    assertFailure(
        h.adminCommands.revokeVerification(pending.employerId(), OFFICER, "x"),
        Codes.INVALID_TRANSITION,
        ErrorKind.INVALID_STATE);

    Registered verified = h.givenVerified("C-2003");
    assertFailure(
        h.adminCommands.revokeVerification(verified.employerId(), OFFICER, "  "),
        Codes.REASON_REQUIRED);
    assertSuccess(
        h.adminCommands.revokeVerification(
            verified.employerId(),
            org.jobsite.buildingblocks.testing.TestActors.ADMIN_ACCOUNT,
            "fraud"));
    assertFailure(
        h.adminCommands.revokeVerification(verified.employerId(), OFFICER, "again"),
        Codes.INVALID_TRANSITION);
    assertThat(h.events(EmployerVerificationRevoked.class, verified.employerId())).hasSize(1);
  }

  @Test
  @DisplayName(
      "T-BC05-A18 AC-BC05-28 BANNED employer, reinstate: ACTIVE, exactly #51 {E, reactivatedAt} and no other event; reinstate an ACTIVE employer -> EMPLOYER_INVALID_TRANSITION")
  void reinstate() {
    Registered r = h.givenActive("C-3001");
    assertSuccess(h.adminCommands.ban(r.employerId(), ADMIN, "spam"));
    h.clock.advance(Duration.ofDays(1));
    Instant at = h.clock.instant();
    List<IntegrationEvent> before = h.events.events();

    assertSuccess(h.adminCommands.reinstate(r.employerId(), ADMIN));

    assertThat(h.employer(r.employerId()).status()).isEqualTo(EmployerStatus.ACTIVE);
    List<IntegrationEvent> after = h.events.events();
    assertThat(after.subList(before.size(), after.size()))
        .containsExactly(new EmployerReactivated(r.employerId(), at));
    assertThat(h.employer(r.employerId()).verificationStatus())
        .isEqualTo(VerificationStatus.PENDING);
    assertFailure(h.adminCommands.reinstate(r.employerId(), ADMIN), Codes.INVALID_TRANSITION);
  }

  @Test
  @DisplayName(
      "AC-BC05-28 INV-16 reinstating a BANNED VERIFIED employer keeps VERIFIED and the badge comes back; a DEACTIVATED employer can be reinstated too")
  void reinstateKeepsVerification() {
    Registered r = h.givenVerified("C-3002");
    assertSuccess(h.adminCommands.ban(r.employerId(), ADMIN, "spam"));
    assertSuccess(h.adminCommands.reinstate(r.employerId(), ADMIN));

    assertThat(h.employer(r.employerId()).verificationStatus())
        .isEqualTo(VerificationStatus.VERIFIED);
    assertThat(badgeInReader(r)).isTrue();

    Registered d = h.givenActive("C-3003");
    assertSuccess(h.adminCommands.deactivate(d.employerId(), ADMIN, "closed"));
    assertSuccess(h.adminCommands.reinstate(d.employerId(), ADMIN));
    assertThat(h.events(EmployerReactivated.class, d.employerId())).hasSize(1);
  }

  @Test
  @DisplayName(
      "T-BC05-A35 AC-BC05-16 INV-02 badge lifecycle in GET profile, EmployerPublicProfileReader and GetMyEmployer: approve -> true, deactivate -> false, reinstate -> true, revoke -> false")
  void badgeLifecycle() {
    Registered r = h.givenManualReview("C-4001");
    assertThat(badgeInReader(r)).isFalse();

    assertSuccess(h.officer.approve(r.employerId(), OFFICER));
    CompanyProfileDto profile =
        assertSuccess(h.bus.ask(new GetCompanyProfileQuery(r.employerId())));
    assertThat(profile.profile().verifiedBadge()).isTrue();
    assertThat(badgeInReader(r)).isTrue();
    assertThat(badgeInMyEmployer(r)).isTrue();

    assertSuccess(h.adminCommands.deactivate(r.employerId(), ADMIN, "check"));
    assertThat(badgeInReader(r)).isFalse();
    assertThat(badgeInMyEmployer(r)).isFalse();

    assertSuccess(h.adminCommands.reinstate(r.employerId(), ADMIN));
    assertThat(badgeInReader(r)).isTrue();
    assertThat(
            assertSuccess(h.bus.ask(new GetCompanyProfileQuery(r.employerId())))
                .profile()
                .verifiedBadge())
        .isTrue();

    assertSuccess(h.adminCommands.revokeVerification(r.employerId(), OFFICER, "fraud"));
    assertThat(badgeInReader(r)).isFalse();
    assertThat(badgeInMyEmployer(r)).isFalse();
  }

  @Test
  @DisplayName(
      "T-BC05-A20 AC-BC05-30 3 employers (2 ACTIVE, 1 BANNED): search(ACTIVE, 0, 10) -> 2 items, totalItems 2; search(null, 0, 2) -> 2 items, totalItems 3; sorted by registeredAt desc with summary fields")
  void search() {
    Registered a = h.givenActive("C-5001");
    h.clock.advance(Duration.ofHours(1));
    Registered b = h.givenActive("C-5002");
    h.clock.advance(Duration.ofHours(1));
    Registered c = h.givenActive("C-5003");
    assertSuccess(h.adminCommands.ban(c.employerId(), ADMIN, "spam"));

    Page<EmployerAccountSummary> active = h.adminReader.search("ACTIVE", 0, 10);
    assertThat(active.totalItems()).isEqualTo(2);
    assertThat(active.items())
        .extracting(EmployerAccountSummary::employerId)
        .containsExactly(b.employerId(), a.employerId());
    EmployerAccountSummary first = active.items().get(0);
    assertThat(first.companyName()).isEqualTo(EmployerHarness.COMPANY_NAME);
    assertThat(first.companyId()).isEqualTo("C-5002");
    assertThat(first.status()).isEqualTo("ACTIVE");
    assertThat(first.verificationStatus()).isEqualTo("PENDING");
    assertThat(first.memberCount()).isEqualTo(1);
    assertThat(first.registeredAt()).isEqualTo(EmployerHarness.T0.plus(Duration.ofHours(1)));

    Page<EmployerAccountSummary> all = h.adminReader.search(null, 0, 2);
    assertThat(all.totalItems()).isEqualTo(3);
    assertThat(all.items())
        .extracting(EmployerAccountSummary::employerId)
        .containsExactly(c.employerId(), b.employerId());
    assertThat(h.adminReader.search(null, 1, 2).items())
        .extracting(EmployerAccountSummary::employerId)
        .containsExactly(a.employerId());
  }

  @Test
  @DisplayName(
      "T-BC05-A34 CX-05 search(null, -1, 10), (null, 0, 0), (null, 0, 101) -> IllegalArgumentException; (null, 0, 100) succeeds")
  void searchPreconditions() {
    assertThatThrownBy(() -> h.adminReader.search(null, -1, 10))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> h.adminReader.search(null, 0, 0))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> h.adminReader.search(null, 0, 101))
        .isInstanceOf(IllegalArgumentException.class);
    assertThat(h.adminReader.search(null, 0, 100).size()).isEqualTo(100);
  }
}
