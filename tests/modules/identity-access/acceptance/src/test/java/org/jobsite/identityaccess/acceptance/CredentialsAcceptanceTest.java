package org.jobsite.identityaccess.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.identityaccess.acceptance.support.IdentityHarness.NEW_PASSWORD;
import static org.jobsite.identityaccess.acceptance.support.IdentityHarness.PASSWORD;
import static org.jobsite.identityaccess.acceptance.support.ResultAssertions.assertFailure;
import static org.jobsite.identityaccess.acceptance.support.ResultAssertions.assertSuccess;

import java.net.URI;
import java.time.Duration;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.buildingblocks.testing.TestActors;
import org.jobsite.identityaccess.acceptance.support.IdentityHarness;
import org.jobsite.identityaccess.acceptance.support.RecordingMessageSender;
import org.jobsite.identityaccess.acceptance.support.RecordingMessageSender.Kind;
import org.jobsite.identityaccess.acceptance.support.RecordingMessageSender.Sent;
import org.jobsite.identityaccess.application.command.ChangePasswordCommand;
import org.jobsite.identityaccess.application.command.LogInOutcome;
import org.jobsite.identityaccess.application.command.RequestEmailVerificationCommand;
import org.jobsite.identityaccess.application.command.RequestPasswordResetCommand;
import org.jobsite.identityaccess.application.command.ResetPasswordCommand;
import org.jobsite.identityaccess.application.command.VerifyEmailCommand;
import org.jobsite.identityaccess.application.query.GetPasswordPolicy;
import org.jobsite.identityaccess.application.query.PasswordPolicyView;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Slice S3 — password change, self-service reset, password policy query, email verification, {@code
 * ContactLookup} (INV-BC01-02, 05, 08, 14; AC-10, 14, 17, 18, 33, 42).
 */
@Tag("BC-01")
class CredentialsAcceptanceTest {

  private static final String EMAIL = "lina@example.ps";
  private static final String MOBILE = "+970599000111";

  private final IdentityHarness iam = new IdentityHarness();

  private Result<Void> requestReset(String loginName) {
    return iam.bus.send(new RequestPasswordResetCommand(loginName));
  }

  private Result<Void> reset(String loginName, String code, String newPassword) {
    return iam.bus.send(new ResetPasswordCommand(loginName, code, newPassword.toCharArray()));
  }

  private String lastResetCode() {
    return iam.sender.last(Kind.PASSWORD_RESET_SMS, MOBILE).code();
  }

  @Test
  @DisplayName(
      "T-BC01-A17 AC-BC01-17 RequestPasswordReset for a known and an unknown login name both succeed with the same result; a reset SMS goes only to the known account's mobile")
  void resetRequestKnownAndUnknown() {
    iam.givenActiveSeeker(EMAIL, MOBILE);
    iam.sender.clear();

    Result<Void> known = requestReset(EMAIL);
    Result<Void> unknown = requestReset("nobody@example.ps");
    Result<Void> unknownMobile = requestReset("+970599999888");

    assertSuccess(known);
    assertThat(unknown).isEqualTo(known);
    assertThat(unknownMobile).isEqualTo(known);
    assertThat(iam.sender.all())
        .containsExactly(
            new Sent(Kind.PASSWORD_RESET_SMS, MOBILE, IdentityHarness.CODE, null, Language.AR));
  }

  @Test
  @DisplayName(
      "AC-BC01-17 a reset by SMS code sets the new password: the old one stops working, PASSWORD_RESET_REQUESTED and PASSWORD_RESET_COMPLETED are logged")
  void resetPassword() {
    UserAccountId id = iam.givenActiveSeeker(EMAIL, MOBILE);
    assertSuccess(requestReset(MOBILE));

    assertSuccess(reset(MOBILE, lastResetCode(), NEW_PASSWORD));

    assertFailure(iam.logIn(EMAIL, PASSWORD), "IDENTITY_ACCESS_INVALID_CREDENTIALS");
    assertThat(assertSuccess(iam.logIn(EMAIL, NEW_PASSWORD)))
        .isInstanceOf(LogInOutcome.Authenticated.class);
    assertThat(iam.accessEventTypesOf(id))
        .contains("PASSWORD_RESET_REQUESTED", "PASSWORD_RESET_COMPLETED");
  }

  @Test
  @DisplayName(
      "T-BC01-A18 AC-BC01-18 a reset code is rejected after one successful use (IDENTITY_ACCESS_RESET_CODE_INVALID)")
  void resetCodeSingleUse() {
    iam.givenActiveSeeker(EMAIL, MOBILE);
    assertSuccess(requestReset(EMAIL));
    String code = lastResetCode();
    assertSuccess(reset(EMAIL, code, NEW_PASSWORD));

    assertFailure(reset(EMAIL, code, "An0therOne"), "IDENTITY_ACCESS_RESET_CODE_INVALID");
    assertSuccess(iam.logIn(EMAIL, NEW_PASSWORD));
  }

  @Test
  @DisplayName(
      "T-BC01-A18 AC-BC01-18 a reset code is rejected after its TTL (10 min) with IDENTITY_ACCESS_RESET_CODE_INVALID")
  void resetCodeExpired() {
    iam.givenActiveSeeker(EMAIL, MOBILE);
    assertSuccess(requestReset(EMAIL));
    iam.clock.advance(Duration.ofMinutes(10).plusSeconds(1));

    assertFailure(
        reset(EMAIL, lastResetCode(), NEW_PASSWORD), "IDENTITY_ACCESS_RESET_CODE_INVALID");
    assertSuccess(iam.logIn(EMAIL, PASSWORD));
  }

  @Test
  @DisplayName(
      "AC-BC01-18 INV-BC01-08 a wrong code or an unknown login name both give IDENTITY_ACCESS_RESET_CODE_INVALID")
  void resetCodeWrong() {
    iam.givenActiveSeeker(EMAIL, MOBILE);
    assertSuccess(requestReset(EMAIL));

    Result<Void> wrong = reset(EMAIL, "000000", NEW_PASSWORD);
    Result<Void> unknown = reset("nobody@example.ps", IdentityHarness.CODE, NEW_PASSWORD);

    assertFailure(wrong, "IDENTITY_ACCESS_RESET_CODE_INVALID");
    assertThat(unknown.error()).isEqualTo(wrong.error());
  }

  @Test
  @DisplayName(
      "AC-BC01-13 AC-BC01-33 ResetPassword with a new password that violates the policy returns IDENTITY_ACCESS_PASSWORD_POLICY_VIOLATION")
  void resetWeakPassword() {
    iam.givenActiveSeeker(EMAIL, MOBILE);
    assertSuccess(requestReset(EMAIL));

    assertFailure(
        reset(EMAIL, lastResetCode(), "short"), "IDENTITY_ACCESS_PASSWORD_POLICY_VIOLATION");
    assertSuccess(iam.logIn(EMAIL, PASSWORD));
  }

  @Test
  @DisplayName(
      "T-BC01-A27 AC-BC01-33 ChangePassword to a password that violates the current policy returns IDENTITY_ACCESS_PASSWORD_POLICY_VIOLATION; the old password keeps working")
  void changePasswordWeak() {
    UserAccountId id = iam.givenActiveSeeker(EMAIL, MOBILE);
    Actor self = TestActors.jobSeeker(id);

    Result<Void> result =
        iam.bus.send(
            new ChangePasswordCommand(self, PASSWORD.toCharArray(), "alllowercase".toCharArray()));

    assertFailure(result, "IDENTITY_ACCESS_PASSWORD_POLICY_VIOLATION");
    assertSuccess(iam.logIn(EMAIL, PASSWORD));
  }

  @Test
  @DisplayName(
      "AC-BC01-33 ChangePassword with a wrong current password returns IDENTITY_ACCESS_INVALID_CREDENTIALS; with the right one the new password works and PASSWORD_CHANGED is logged")
  void changePassword() {
    UserAccountId id = iam.givenActiveSeeker(EMAIL, MOBILE);
    Actor self = TestActors.jobSeeker(id);

    assertFailure(
        iam.bus.send(
            new ChangePasswordCommand(self, "Wrong0ne".toCharArray(), NEW_PASSWORD.toCharArray())),
        "IDENTITY_ACCESS_INVALID_CREDENTIALS");
    assertSuccess(
        iam.bus.send(
            new ChangePasswordCommand(self, PASSWORD.toCharArray(), NEW_PASSWORD.toCharArray())));

    assertFailure(iam.logIn(EMAIL, PASSWORD), "IDENTITY_ACCESS_INVALID_CREDENTIALS");
    assertSuccess(iam.logIn(EMAIL, NEW_PASSWORD));
    assertThat(iam.accessEventTypesOf(id)).contains("PASSWORD_CHANGED");
  }

  @Test
  @DisplayName(
      "AC-BC01-14 GetPasswordPolicy returns the current rules (defaults: min 8, upper, lower, digit, no symbol)")
  void passwordPolicyQuery() {
    PasswordPolicyView policy = assertSuccess(iam.bus.ask(new GetPasswordPolicy()));

    assertThat(policy).isEqualTo(new PasswordPolicyView(8, true, true, true, false));
  }

  @Test
  @DisplayName(
      "T-BC01-A28 AC-BC01-10 AC-BC01-42 RequestEmailVerification sends a link by email only (no SMS); VerifyEmail(token) sets emailVerified, reusing the token returns IDENTITY_ACCESS_EMAIL_TOKEN_INVALID")
  void emailVerification() {
    UserAccountId id = iam.givenActiveSeeker(EMAIL, MOBILE);
    iam.sender.clear();
    assertThat(iam.contactLookup.findContact(id).orElseThrow().emailVerified()).isFalse();

    assertSuccess(iam.bus.send(new RequestEmailVerificationCommand(TestActors.jobSeeker(id))));

    assertThat(iam.sender.all()).noneMatch(Sent::isSms);
    Sent mail = iam.sender.last(Kind.EMAIL_VERIFICATION_LINK, EMAIL);
    assertThat(mail.language()).isEqualTo(Language.AR);
    URI link = mail.link();
    assertThat(link.toString()).startsWith(IdentityHarness.PUBLIC_BASE_URL.toString());
    String token = RecordingMessageSender.tokenOf(link);
    assertThat(iam.contactLookup.findContact(id).orElseThrow().emailVerified()).isFalse();

    assertSuccess(iam.bus.send(new VerifyEmailCommand(token)));

    assertThat(iam.contactLookup.findContact(id).orElseThrow().emailVerified()).isTrue();
    assertFailure(
        iam.bus.send(new VerifyEmailCommand(token)), "IDENTITY_ACCESS_EMAIL_TOKEN_INVALID");
    assertThat(iam.accessEventTypesOf(id)).contains("EMAIL_VERIFIED");
  }

  @Test
  @DisplayName(
      "AC-BC01-10 an expired email token (after 24 h) or an unknown token returns IDENTITY_ACCESS_EMAIL_TOKEN_INVALID")
  void emailTokenExpired() {
    UserAccountId id = iam.givenActiveSeeker(EMAIL, MOBILE);
    assertSuccess(iam.bus.send(new RequestEmailVerificationCommand(TestActors.jobSeeker(id))));
    String token =
        RecordingMessageSender.tokenOf(iam.sender.last(Kind.EMAIL_VERIFICATION_LINK, EMAIL).link());
    iam.clock.advance(Duration.ofHours(24).plusSeconds(1));

    assertFailure(
        iam.bus.send(new VerifyEmailCommand(token)), "IDENTITY_ACCESS_EMAIL_TOKEN_INVALID");
    assertFailure(
        iam.bus.send(new VerifyEmailCommand("garbage-token")),
        "IDENTITY_ACCESS_EMAIL_TOKEN_INVALID");
    assertThat(iam.contactLookup.findContact(id).orElseThrow().emailVerified()).isFalse();
  }

  @Test
  @DisplayName("AC-BC01-42 activation and reset codes go by SMS only; no event ever carries a code")
  void codesBySmsOnly() {
    iam.givenActiveSeeker(EMAIL, MOBILE);
    assertSuccess(requestReset(EMAIL));

    assertThat(iam.sender.all())
        .extracting(Sent::kind)
        .containsExactly(Kind.ACTIVATION_SMS, Kind.PASSWORD_RESET_SMS);
    assertThat(iam.events.events())
        .allSatisfy(e -> assertThat(e.toString()).doesNotContain(IdentityHarness.CODE));
  }
}
