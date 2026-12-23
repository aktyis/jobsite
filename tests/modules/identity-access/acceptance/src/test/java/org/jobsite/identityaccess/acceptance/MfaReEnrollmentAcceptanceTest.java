package org.jobsite.identityaccess.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.identityaccess.acceptance.support.IdentityHarness.PASSWORD;
import static org.jobsite.identityaccess.acceptance.support.IdentityHarness.VALID_TOTP;
import static org.jobsite.identityaccess.acceptance.support.ResultAssertions.assertFailure;
import static org.jobsite.identityaccess.acceptance.support.ResultAssertions.assertSuccess;

import java.util.ArrayList;
import java.util.List;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.buildingblocks.testing.TestActors;
import org.jobsite.identityaccess.acceptance.support.IdentityHarness;
import org.jobsite.identityaccess.application.command.ConfirmMfaEnrollmentCommand;
import org.jobsite.identityaccess.application.command.EnrollMfaCommand;
import org.jobsite.identityaccess.application.command.LogInOutcome;
import org.jobsite.identityaccess.application.command.MfaEnrollmentView;
import org.jobsite.identityaccess.application.command.VerifyMfaCodeCommand;
import org.jobsite.identityaccess.contracts.events.AccountLocked;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * T-BC01-A39 (G-W1-BC01-REENROLL; AC-BC01-43, INV-BC01-22, INV-BC01-07): starting a TOTP
 * re-enrollment needs a valid, unreplayed current TOTP code. The {@code
 * FakeExternalIdentityProvider} accepts only {@code VALID_TOTP}; its opt-in replay guard models the
 * adapters' last-step check. A pending secret is observed as a {@code beginTotpEnrollment} call
 * recorded by the fake.
 */
@Tag("BC-01")
class MfaReEnrollmentAcceptanceTest {

  private static final String EMAIL = "lina@example.ps";
  private static final String MOBILE = "+970599000111";
  private static final String WRONG = "000000";

  private final IdentityHarness iam = new IdentityHarness();

  /** An ACTIVE seeker whose TOTP factor is confirmed (MFA enabled, AC-BC01-11). */
  private UserAccountId givenMfaSeeker() {
    UserAccountId id = iam.givenActiveSeeker(EMAIL, MOBILE);
    Actor self = TestActors.jobSeeker(id);
    assertSuccess(iam.bus.send(new EnrollMfaCommand(self, null)));
    assertSuccess(iam.bus.send(new ConfirmMfaEnrollmentCommand(self, VALID_TOTP)));
    iam.events.clear();
    return id;
  }

  private Result<MfaEnrollmentView> reEnroll(UserAccountId id, String currentCode) {
    return iam.bus.send(new EnrollMfaCommand(TestActors.jobSeeker(id), currentCode));
  }

  @Test
  @DisplayName(
      "T-BC01-A39 AC-BC01-43 INV-BC01-22 re-enrollment: no code and a wrong code give MFA_CODE_INVALID without a pending secret; a valid code starts it with the old factor still confirmed; the replayed code is refused; the 5th counted failure locks the account once")
  void reEnrollmentNeedsCurrentCode() {
    UserAccountId id = givenMfaSeeker();
    iam.idp.setTotpReplayGuard(true);
    int begunBefore = iam.idp.totpEnrollmentsBegun(id);

    assertFailure(reEnroll(id, null), "IDENTITY_ACCESS_MFA_CODE_INVALID");
    assertThat(iam.idp.totpEnrollmentsBegun(id)).as("no pending secret").isEqualTo(begunBefore);

    assertFailure(reEnroll(id, WRONG), "IDENTITY_ACCESS_MFA_CODE_INVALID");
    assertThat(iam.idp.totpEnrollmentsBegun(id)).as("no pending secret").isEqualTo(begunBefore);
    assertThat(iam.idp.isTotpConfirmed(id)).as("confirmed factor unchanged").isTrue();
    assertThat(iam.accessEventTypesOf(id)).contains("MFA_FAILED");

    MfaEnrollmentView view = assertSuccess(reEnroll(id, VALID_TOTP));
    assertThat(view.otpauthUri()).startsWith("otpauth://totp/");
    assertThat(iam.idp.totpEnrollmentsBegun(id)).isEqualTo(begunBefore + 1);
    assertThat(iam.idp.isTotpConfirmed(id))
        .as("the old factor stays active until ConfirmMfaEnrollment")
        .isTrue();

    assertFailure(reEnroll(id, VALID_TOTP), "IDENTITY_ACCESS_MFA_CODE_INVALID");
    assertThat(iam.idp.totpEnrollmentsBegun(id))
        .as("replay creates nothing")
        .isEqualTo(begunBefore + 1);

    List<String> codes = new ArrayList<>();
    for (int i = 0; i < 4; i++) {
      Result<MfaEnrollmentView> r = reEnroll(id, WRONG);
      assertThat(r.isFailure()).isTrue();
      codes.add(r.error().code());
    }

    assertThat(codes)
        .allSatisfy(c ->
            assertThat(c)
                .isIn("IDENTITY_ACCESS_MFA_CODE_INVALID", "IDENTITY_ACCESS_ACCOUNT_LOCKED"));
    assertThat(codes.get(3)).isEqualTo("IDENTITY_ACCESS_ACCOUNT_LOCKED");
    assertThat(iam.events.eventsOfType(AccountLocked.class))
        .singleElement()
        .satisfies(e -> assertThat(e.userAccountId()).isEqualTo(id));
    assertFailure(iam.logIn(EMAIL, PASSWORD), "IDENTITY_ACCESS_ACCOUNT_LOCKED");
  }

  @Test
  @DisplayName(
      "T-BC01-A39 AC-BC01-43 INV-BC01-22 each replay of the current code counts toward lockout: after one valid use, replays 1-4 give MFA_CODE_INVALID and log MFA_FAILED, the 5th gives ACCOUNT_LOCKED with exactly one AccountLocked")
  void replaysCountTowardLockout() {
    UserAccountId id = givenMfaSeeker();
    iam.idp.setTotpReplayGuard(true);
    assertSuccess(reEnroll(id, VALID_TOTP));

    for (int i = 0; i < 4; i++) {
      assertFailure(reEnroll(id, VALID_TOTP), "IDENTITY_ACCESS_MFA_CODE_INVALID");
    }
    assertThat(iam.events.eventsOfType(AccountLocked.class)).isEmpty();
    assertThat(iam.accessEventTypesOf(id)).contains("MFA_FAILED");

    assertFailure(reEnroll(id, VALID_TOTP), "IDENTITY_ACCESS_ACCOUNT_LOCKED");

    assertThat(iam.events.eventsOfType(AccountLocked.class))
        .singleElement()
        .satisfies(e -> assertThat(e.userAccountId()).isEqualTo(id));
  }

  @Test
  @DisplayName(
      "T-BC01-A39 AC-BC01-43 INV-BC01-07 a missing current code is not counted; each wrong code is: after 6 missing and 4 wrong codes the account is still open, the 5th wrong code locks it")
  void missingCodeNotCountedWrongCodeCounted() {
    UserAccountId id = givenMfaSeeker();

    for (int i = 0; i < 6; i++) {
      assertFailure(reEnroll(id, null), "IDENTITY_ACCESS_MFA_CODE_INVALID");
    }
    for (int i = 0; i < 4; i++) {
      assertFailure(reEnroll(id, WRONG), "IDENTITY_ACCESS_MFA_CODE_INVALID");
    }
    assertThat(iam.events.eventsOfType(AccountLocked.class)).isEmpty();

    assertFailure(reEnroll(id, WRONG), "IDENTITY_ACCESS_ACCOUNT_LOCKED");

    assertThat(iam.events.eventsOfType(AccountLocked.class)).hasSize(1);
    assertThat(iam.accessEventTypesOf(id)).contains("MFA_FAILED", "ACCOUNT_LOCKED");
  }

  @Test
  @DisplayName(
      "T-BC01-A39 AC-BC01-43 after a refused re-enrollment the confirmed factor still verifies a login")
  void refusedReEnrollmentKeepsFactor() {
    UserAccountId id = givenMfaSeeker();

    assertFailure(reEnroll(id, WRONG), "IDENTITY_ACCESS_MFA_CODE_INVALID");

    LogInOutcome outcome = assertSuccess(iam.logIn(EMAIL, PASSWORD));
    assertThat(outcome).isInstanceOf(LogInOutcome.MfaRequired.class);
    assertSuccess(
        iam.bus.send(
            new VerifyMfaCodeCommand(
                ((LogInOutcome.MfaRequired) outcome).mfaChallengeToken(), VALID_TOTP)));
    assertThat(iam.idp.lastIssued().mfaVerified()).isTrue();
  }

  @Test
  @DisplayName(
      "T-BC01-A39 AC-BC01-43 a first enrollment (MFA not enabled) needs no code; a currentCode given then is ignored")
  void firstEnrollmentNeedsNoCode() {
    UserAccountId first = iam.givenActiveSeeker(EMAIL, MOBILE);
    UserAccountId second = iam.givenActiveSeeker("rami@example.ps", "+970599000222");

    MfaEnrollmentView noCode = assertSuccess(reEnroll(first, null));
    MfaEnrollmentView ignored = assertSuccess(reEnroll(second, WRONG));

    assertThat(noCode.otpauthUri()).startsWith("otpauth://totp/");
    assertThat(ignored.otpauthUri()).startsWith("otpauth://totp/");
    assertThat(iam.accessEventTypesOf(second)).doesNotContain("MFA_FAILED");
  }

  @Test
  @DisplayName(
      "T-BC01-A39 AC-BC01-43 re-enrollment of a LOCKED account gives ACCOUNT_LOCKED even with a valid code; no pending secret")
  void lockedAccountCannotReEnroll() {
    UserAccountId id = givenMfaSeeker();
    for (int i = 0; i < 5; i++) {
      assertThat(iam.logIn(EMAIL, "Wrong0ne").isFailure()).isTrue();
    }
    assertThat(iam.events.eventsOfType(AccountLocked.class)).hasSize(1);
    int begunBefore = iam.idp.totpEnrollmentsBegun(id);

    assertFailure(reEnroll(id, VALID_TOTP), "IDENTITY_ACCESS_ACCOUNT_LOCKED");

    assertThat(iam.idp.totpEnrollmentsBegun(id)).isEqualTo(begunBefore);
  }

  @Test
  @DisplayName(
      "T-BC01-A39 AC-BC01-43 INV-BC01-07 re-enrollment with the IdP down gives PROVIDER_UNAVAILABLE and never counts toward the lockout")
  void reEnrollmentOutageNotCounted() {
    UserAccountId id = givenMfaSeeker();
    iam.idp.setUnavailable(true);

    for (int i = 0; i < 5; i++) {
      assertFailure(reEnroll(id, VALID_TOTP), "IDENTITY_ACCESS_PROVIDER_UNAVAILABLE");
    }

    iam.idp.setUnavailable(false);
    assertThat(iam.accessEventTypesOf(id)).doesNotContain("MFA_FAILED", "ACCOUNT_LOCKED");
    for (int i = 0; i < 4; i++) {
      assertFailure(reEnroll(id, WRONG), "IDENTITY_ACCESS_MFA_CODE_INVALID");
    }
    assertThat(iam.events.eventsOfType(AccountLocked.class)).isEmpty();
    assertSuccess(reEnroll(id, VALID_TOTP));
  }
}
