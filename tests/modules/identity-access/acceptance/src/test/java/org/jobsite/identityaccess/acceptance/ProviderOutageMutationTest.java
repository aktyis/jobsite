package org.jobsite.identityaccess.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.identityaccess.acceptance.support.IdentityHarness.PASSWORD;
import static org.jobsite.identityaccess.acceptance.support.IdentityHarness.VALID_TOTP;
import static org.jobsite.identityaccess.acceptance.support.ResultAssertions.assertFailure;
import static org.jobsite.identityaccess.acceptance.support.ResultAssertions.assertSuccess;

import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.buildingblocks.testing.TestActors;
import org.jobsite.identityaccess.acceptance.support.IdentityHarness;
import org.jobsite.identityaccess.application.command.ConfirmMfaEnrollmentCommand;
import org.jobsite.identityaccess.application.command.EnrollMfaCommand;
import org.jobsite.identityaccess.application.command.LogInOutcome;
import org.jobsite.identityaccess.application.command.VerifyMfaCodeCommand;
import org.jobsite.identityaccess.contracts.events.AccountLocked;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Mutation-kill tests T2b ({@code build/reviews/BC-01.mutation.md}; decision P3-BC01-MUT-T2b in
 * {@code build/questions.md} §O): LogIn and VerifyMfaCode answer {@code
 * IDENTITY_ACCESS_PROVIDER_UNAVAILABLE} when the IdP is down, and an outage never counts toward the
 * lockout (INV-BC01-07).
 */
@Tag("BC-01")
class ProviderOutageMutationTest {

  private static final String EMAIL = "lina@example.ps";
  private static final String MOBILE = "+970599000111";

  private final IdentityHarness iam = new IdentityHarness();

  @Test
  @DisplayName(
      "T2b P3-BC01-MUT-T2b LogIn with the IdP down gives PROVIDER_UNAVAILABLE, writes no LOGIN_FAILED; five outages do not count toward the lockout")
  void logInOutageNeverLocks() {
    UserAccountId id = iam.givenActiveSeeker(EMAIL, MOBILE);
    iam.events.clear();
    iam.idp.setUnavailable(true);

    for (int i = 0; i < 5; i++) {
      assertFailure(iam.logIn(EMAIL, PASSWORD), "IDENTITY_ACCESS_PROVIDER_UNAVAILABLE");
    }

    iam.idp.setUnavailable(false);
    assertThat(iam.accessEventTypesOf(id)).doesNotContain("LOGIN_FAILED", "ACCOUNT_LOCKED");
    // four real failures stay below the threshold of five: the outages counted nothing
    for (int i = 0; i < 4; i++) {
      assertFailure(iam.logIn(EMAIL, "Wrong0ne"), "IDENTITY_ACCESS_INVALID_CREDENTIALS");
    }
    assertThat(iam.events.eventsOfType(AccountLocked.class)).isEmpty();
    assertThat(assertSuccess(iam.logIn(EMAIL, PASSWORD)))
        .isInstanceOf(LogInOutcome.Authenticated.class);
  }

  @Test
  @DisplayName(
      "T2b P3-BC01-MUT-T2b VerifyMfaCode with the IdP down gives PROVIDER_UNAVAILABLE, writes no MFA_FAILED; five outages do not count toward the lockout")
  void verifyMfaOutageNeverLocks() {
    UserAccountId id = iam.givenActiveSeeker(EMAIL, MOBILE);
    Actor self = TestActors.jobSeeker(id);
    assertSuccess(iam.bus.send(new EnrollMfaCommand(self, null)));
    assertSuccess(iam.bus.send(new ConfirmMfaEnrollmentCommand(self, VALID_TOTP)));
    String challenge =
        ((LogInOutcome.MfaRequired) assertSuccess(iam.logIn(EMAIL, PASSWORD))).mfaChallengeToken();
    iam.events.clear();
    iam.idp.setUnavailable(true);

    for (int i = 0; i < 5; i++) {
      assertFailure(
          iam.bus.send(new VerifyMfaCodeCommand(challenge, VALID_TOTP)),
          "IDENTITY_ACCESS_PROVIDER_UNAVAILABLE");
    }

    iam.idp.setUnavailable(false);
    assertThat(iam.accessEventTypesOf(id)).doesNotContain("MFA_FAILED", "ACCOUNT_LOCKED");
    for (int i = 0; i < 4; i++) {
      assertFailure(
          iam.bus.send(new VerifyMfaCodeCommand(challenge, "00000" + i)),
          "IDENTITY_ACCESS_MFA_CODE_INVALID");
    }
    assertThat(iam.events.eventsOfType(AccountLocked.class)).isEmpty();
    assertSuccess(iam.bus.send(new VerifyMfaCodeCommand(challenge, VALID_TOTP)));
    assertThat(iam.idp.lastIssued().mfaVerified()).isTrue();
  }
}
