package org.jobsite.identityaccess.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.identityaccess.acceptance.support.IdentityHarness.PASSWORD;
import static org.jobsite.identityaccess.acceptance.support.IdentityHarness.T0;
import static org.jobsite.identityaccess.acceptance.support.ResultAssertions.assertSuccess;

import java.time.Duration;
import java.util.Set;
import org.jobsite.buildingblocks.sharedkernel.Role;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.identityaccess.acceptance.support.IdentityHarness;
import org.jobsite.identityaccess.application.command.LogInOutcome;
import org.jobsite.identityaccess.application.query.GetCurrentSession;
import org.jobsite.jobseekerprofile.contracts.events.SeekerDataPurged;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Mutation-kill test T4 ({@code build/reviews/BC-01.mutation.md}; arch N-4): #8 {@code
 * AccountDeletionRequested} names job seekers only (INV-BC01-17), so an id that belongs to an
 * employer or staff account is ignored: no purge, no IdP disable, no ack.
 */
@Tag("BC-01")
class PurgeScopeMutationTest {

  private final IdentityHarness iam = new IdentityHarness();

  @Test
  @DisplayName(
      "T4 arch N-4 INV-BC01-17 #8 for an ACTIVE employer: success, account stays ACTIVE and can log in; no IdP disable, no ACCOUNT_PURGE_STARTED, no SeekerDataPurged")
  void employerIsNotPurged() {
    UserAccountId employer =
        iam.givenActiveEmployer("owner@acme.ps", "+970599300300", Role.EMPLOYER_OWNER);
    iam.events.clear();

    assertSuccess(iam.deliver(iam.deletionRequested(employer)));
    iam.clock.set(T0.plus(Duration.ofMinutes(61)));
    iam.purgeRunner.run();

    assertThat(iam.idp.isDisabled(employer)).isFalse();
    assertThat(iam.idp.deleted()).doesNotContain(employer);
    assertThat(iam.accessEventTypesOf(employer))
        .doesNotContain("ACCOUNT_PURGE_STARTED", "ACCOUNT_PURGED");
    assertThat(iam.events.eventsOfType(SeekerDataPurged.class)).isEmpty();
    assertThat(iam.contactLookup.findContact(employer)).isPresent();
    assertThat(assertSuccess(iam.logIn("owner@acme.ps", PASSWORD)))
        .isInstanceOf(LogInOutcome.Authenticated.class);
  }

  @Test
  @DisplayName(
      "T4 arch N-4 INV-BC01-17 #8 for a STAFF account: success, its session survives, it can still log in; no IdP disable, no ACCOUNT_PURGE_STARTED, no SeekerDataPurged")
  void staffIsNotPurged() {
    IdentityHarness.Staff staff =
        iam.givenStaffWithSession("editor@jobsite.ps", "+970599100100", Set.of(Role.ADMIN));
    iam.events.clear();
    // the seed's set-password step already revoked once (S4); #8 must add none
    int revocationsBefore = iam.idp.sessionRevocations().size();

    assertSuccess(iam.deliver(iam.deletionRequested(staff.id())));
    iam.clock.set(T0.plus(Duration.ofMinutes(61)));
    iam.purgeRunner.run();

    assertThat(iam.idp.isDisabled(staff.id())).isFalse();
    assertThat(iam.idp.sessionRevocations()).hasSize(revocationsBefore);
    assertThat(iam.idp.deleted()).doesNotContain(staff.id());
    assertThat(iam.accessEventTypesOf(staff.id()))
        .doesNotContain("ACCOUNT_PURGE_STARTED", "ACCOUNT_PURGED");
    assertThat(iam.events.eventsOfType(SeekerDataPurged.class)).isEmpty();
    assertThat(iam.contactLookup.findContact(staff.id())).isPresent();
    assertThat(assertSuccess(iam.logIn("editor@jobsite.ps", PASSWORD)))
        .isInstanceOf(LogInOutcome.MfaRequired.class);
  }

  @Test
  @DisplayName(
      "T4 arch N-4 #8 for a STAFF account leaves its open session live at once (no session revocation)")
  void staffSessionSurvives() {
    IdentityHarness.Staff staff =
        iam.givenStaffWithSession("editor@jobsite.ps", "+970599100100", Set.of(Role.ADMIN));

    assertSuccess(iam.deliver(iam.deletionRequested(staff.id())));

    assertSuccess(iam.bus.ask(new GetCurrentSession(staff.sessionId())));
  }
}
