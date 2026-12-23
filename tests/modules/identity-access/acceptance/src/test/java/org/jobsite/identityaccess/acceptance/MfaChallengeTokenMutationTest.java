package org.jobsite.identityaccess.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.identityaccess.acceptance.support.IdentityHarness.ADMIN;
import static org.jobsite.identityaccess.acceptance.support.IdentityHarness.ADMIN_ACCOUNT;
import static org.jobsite.identityaccess.acceptance.support.IdentityHarness.PASSWORD;
import static org.jobsite.identityaccess.acceptance.support.IdentityHarness.VALID_TOTP;
import static org.jobsite.identityaccess.acceptance.support.ResultAssertions.assertFailure;
import static org.jobsite.identityaccess.acceptance.support.ResultAssertions.assertSuccess;

import java.time.Duration;
import java.util.Set;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.Role;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.buildingblocks.testing.TestActors;
import org.jobsite.identityaccess.acceptance.support.IdentityHarness;
import org.jobsite.identityaccess.acceptance.support.RecordingMessageSender;
import org.jobsite.identityaccess.acceptance.support.RecordingMessageSender.Kind;
import org.jobsite.identityaccess.application.command.CompleteFirstLoginMfaEnrollmentCommand;
import org.jobsite.identityaccess.application.command.ConfirmMfaEnrollmentCommand;
import org.jobsite.identityaccess.application.command.CreateStaffAccountCommand;
import org.jobsite.identityaccess.application.command.EnrollMfaCommand;
import org.jobsite.identityaccess.application.command.LogInOutcome;
import org.jobsite.identityaccess.application.command.RequestEmailVerificationCommand;
import org.jobsite.identityaccess.application.command.VerifyEmailCommand;
import org.jobsite.identityaccess.application.command.VerifyMfaCodeCommand;
import org.jobsite.identityaccess.domain.model.IssuedTokens;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Mutation-kill tests T2 ({@code build/reviews/BC-01.mutation.md}): integrity of the MFA challenge
 * token (single use, expiry, purpose, tamper, superseded by a newer challenge; INV-BC01-05,
 * INV-BC01-09, INV-BC01-16; §10 VerifyMfaCode, CompleteFirstLoginMfaEnrollment, VerifyEmail).
 */
@Tag("BC-01")
class MfaChallengeTokenMutationTest {

  private static final String EMAIL = "lina@example.ps";
  private static final String MOBILE = "+970599000111";
  private static final String STAFF_EMAIL = "editor@jobsite.ps";
  private static final String STAFF_MOBILE = "+970599100100";

  private final IdentityHarness iam = new IdentityHarness();

  /** An ACTIVE seeker with TOTP enrolled voluntarily (AC-BC01-11). */
  private UserAccountId givenMfaSeeker() {
    UserAccountId id = iam.givenActiveSeeker(EMAIL, MOBILE);
    Actor self = TestActors.jobSeeker(id);
    assertSuccess(iam.bus.send(new EnrollMfaCommand(self, null)));
    assertSuccess(iam.bus.send(new ConfirmMfaEnrollmentCommand(self, VALID_TOTP)));
    return id;
  }

  private String challenge() {
    LogInOutcome outcome = assertSuccess(iam.logIn(EMAIL, PASSWORD));
    assertThat(outcome).isInstanceOf(LogInOutcome.MfaRequired.class);
    return ((LogInOutcome.MfaRequired) outcome).mfaChallengeToken();
  }

  private Result<IssuedTokens> verify(String token, String code) {
    return iam.bus.send(new VerifyMfaCodeCommand(token, code));
  }

  private static String idPart(String token) {
    return token.substring(0, token.indexOf('.'));
  }

  private static String secretPart(String token) {
    return token.substring(token.indexOf('.') + 1);
  }

  @Test
  @DisplayName(
      "T2 INV-BC01-05 an MFA challenge token after its TTL gives MFA_CODE_INVALID and no tokens")
  void expiredChallenge() {
    givenMfaSeeker();
    String token = challenge();
    int issued = iam.idp.issued().size();

    iam.clock.advance(Duration.ofHours(1));

    assertFailure(verify(token, VALID_TOTP), "IDENTITY_ACCESS_MFA_CODE_INVALID");
    assertThat(iam.idp.issued()).hasSize(issued);
  }

  @Test
  @DisplayName(
      "T2 a challenge token with a changed secret, or with an unknown id, gives MFA_CODE_INVALID and no tokens")
  void tamperedOrUnknownChallenge() {
    givenMfaSeeker();
    String token = challenge();
    int issued = iam.idp.issued().size();
    String secret = secretPart(token);
    String flipped = (secret.charAt(0) == 'A' ? 'B' : 'A') + secret.substring(1);

    assertFailure(
        verify(idPart(token) + "." + flipped, VALID_TOTP), "IDENTITY_ACCESS_MFA_CODE_INVALID");
    assertFailure(
        verify(UUID.fromString("00000000-0000-4000-b000-00000000c0de") + "." + secret, VALID_TOTP),
        "IDENTITY_ACCESS_MFA_CODE_INVALID");
    assertFailure(verify("garbage", VALID_TOTP), "IDENTITY_ACCESS_MFA_CODE_INVALID");
    assertThat(iam.idp.issued()).hasSize(issued);
    // the genuine token still works
    assertSuccess(verify(token, VALID_TOTP));
  }

  @Test
  @DisplayName(
      "T2 a valid email-verification link token passed as mfaChallengeToken gives MFA_CODE_INVALID: the password step cannot be skipped")
  void emailLinkIsNotAnMfaChallenge() {
    UserAccountId id = givenMfaSeeker();
    assertSuccess(iam.bus.send(new RequestEmailVerificationCommand(TestActors.jobSeeker(id))));
    String emailToken =
        RecordingMessageSender.tokenOf(iam.sender.last(Kind.EMAIL_VERIFICATION_LINK, EMAIL).link());
    int issued = iam.idp.issued().size();

    assertFailure(verify(emailToken, VALID_TOTP), "IDENTITY_ACCESS_MFA_CODE_INVALID");

    assertThat(iam.idp.issued()).hasSize(issued);
    // the link itself is unharmed
    assertSuccess(iam.bus.send(new VerifyEmailCommand(emailToken)));
  }

  @Test
  @DisplayName(
      "T2 INV-BC01-05 a challenge token is single use: replayed after one success it gives MFA_CODE_INVALID")
  void challengeSingleUse() {
    givenMfaSeeker();
    String token = challenge();
    assertSuccess(verify(token, VALID_TOTP));
    int issued = iam.idp.issued().size();

    assertFailure(verify(token, VALID_TOTP), "IDENTITY_ACCESS_MFA_CODE_INVALID");
    assertThat(iam.idp.issued()).hasSize(issued);
  }

  @Test
  @DisplayName(
      "T2 INV-BC01-05 a second LogIn supersedes the first challenge: the first token gives MFA_CODE_INVALID, the second works")
  void newerChallengeInvalidatesOlder() {
    givenMfaSeeker();
    String first = challenge();
    String second = challenge();
    int issued = iam.idp.issued().size();

    assertFailure(verify(first, VALID_TOTP), "IDENTITY_ACCESS_MFA_CODE_INVALID");
    assertThat(iam.idp.issued()).hasSize(issued);
    assertSuccess(verify(second, VALID_TOTP));
  }

  @Test
  @DisplayName(
      "T2 INV-BC01-16 an account DISABLED after the challenge was issued gets ACCOUNT_DISABLED on VerifyMfaCode and no tokens")
  void disabledBetweenPasswordAndMfa() {
    UserAccountId id = givenMfaSeeker();
    String token = challenge();
    assertSuccess(iam.identityAdministration.disableUserAccount(id, ADMIN_ACCOUNT, "BANNED"));
    int issued = iam.idp.issued().size();

    assertFailure(verify(token, VALID_TOTP), "IDENTITY_ACCESS_ACCOUNT_DISABLED");
    assertThat(iam.idp.issued()).hasSize(issued);
  }

  @Test
  @DisplayName(
      "T2 INV-BC01-07 once wrong TOTP codes lock the account, the valid code on the same challenge gets ACCOUNT_LOCKED and no tokens")
  void lockedBetweenPasswordAndMfa() {
    givenMfaSeeker();
    String token = challenge();
    for (int i = 0; i < 5; i++) {
      assertThat(verify(token, "00000" + i).isFailure()).isTrue();
    }
    int issued = iam.idp.issued().size();

    assertFailure(verify(token, VALID_TOTP), "IDENTITY_ACCESS_ACCOUNT_LOCKED");
    assertThat(iam.idp.issued()).hasSize(issued);
  }

  @Test
  @DisplayName(
      "T2 AC-BC01-10 an MFA challenge token passed to VerifyEmail gives EMAIL_TOKEN_INVALID and emailVerified stays false")
  void mfaChallengeIsNotAnEmailLink() {
    UserAccountId id = givenMfaSeeker();
    String token = challenge();

    assertFailure(
        iam.bus.send(new VerifyEmailCommand(token)), "IDENTITY_ACCESS_EMAIL_TOKEN_INVALID");

    assertThat(iam.contactLookup.findContact(id).orElseThrow().emailVerified()).isFalse();
    assertThat(iam.accessEventTypesOf(id)).doesNotContain("EMAIL_VERIFIED");
  }

  @Test
  @DisplayName(
      "T2 INV-BC01-16 CompleteFirstLoginMfaEnrollment for a staff account disabled after the ticket was issued gives ACCOUNT_DISABLED; MFA stays off")
  void firstLoginEnrollmentOfDisabledStaff() {
    UserAccountId staff =
        assertSuccess(
            iam.bus.send(
                new CreateStaffAccountCommand(
                    STAFF_EMAIL, STAFF_MOBILE, Set.of(Role.ADMIN), Language.EN, ADMIN)));
    iam.givenPasswordSetWithSmsCode(STAFF_EMAIL, STAFF_MOBILE, PASSWORD);
    String ticket =
        ((LogInOutcome.MfaEnrollmentRequired) assertSuccess(iam.logIn(STAFF_EMAIL, PASSWORD)))
            .mfaEnrollmentToken();
    assertSuccess(iam.identityAdministration.disableUserAccount(staff, ADMIN_ACCOUNT, "BANNED"));

    assertFailure(
        iam.bus.send(new CompleteFirstLoginMfaEnrollmentCommand(ticket, VALID_TOTP)),
        "IDENTITY_ACCESS_ACCOUNT_DISABLED");

    assertThat(iam.idp.issued()).isEmpty();
    assertThat(iam.accessEventTypesOf(staff)).doesNotContain("MFA_ENABLED");
    assertSuccess(iam.identityAdministration.enableUserAccount(staff, ADMIN_ACCOUNT));
    assertThat(assertSuccess(iam.logIn(STAFF_EMAIL, PASSWORD)))
        .isInstanceOf(LogInOutcome.MfaEnrollmentRequired.class);
  }
}
