package org.jobsite.identityaccess.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.identityaccess.acceptance.support.IdentityHarness.PASSWORD;
import static org.jobsite.identityaccess.acceptance.support.IdentityHarness.VALID_TOTP;
import static org.jobsite.identityaccess.acceptance.support.ResultAssertions.assertSuccess;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Role;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.buildingblocks.testing.TestActors;
import org.jobsite.identityaccess.acceptance.support.IdentityHarness;
import org.jobsite.identityaccess.acceptance.support.LogCapture;
import org.jobsite.identityaccess.acceptance.support.RecordingMessageSender;
import org.jobsite.identityaccess.acceptance.support.RecordingMessageSender.Kind;
import org.jobsite.identityaccess.application.command.ChangePasswordCommand;
import org.jobsite.identityaccess.application.command.RequestEmailVerificationCommand;
import org.jobsite.identityaccess.application.command.RequestPasswordResetCommand;
import org.jobsite.identityaccess.application.command.ResetPasswordCommand;
import org.jobsite.identityaccess.application.command.VerifyEmailCommand;
import org.jobsite.identityaccess.application.command.VerifyMfaCodeCommand;
import org.jobsite.identityaccess.contracts.api.AccessLogEntryView;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Slice S9 — INV-BC01-14 / AC-24: passwords, OTP and reset codes and email tokens never appear in
 * application log output, access-log rows, events or error messages (the {@code
 * RecordingMessageSender} replaces the local-only logging stub, so no code may be logged at all).
 */
@Tag("BC-01")
class NoSecretsAcceptanceTest {

  private static final String EMAIL = "lina@example.ps";
  private static final String MOBILE = "+970599000111";
  private static final String WRONG = "Wr0ngPassw0rdXyz";
  private static final String NEXT = "Nxt5ecretQ";
  private static final String RESET_CODE = "975310";
  private static final String MFA_WRONG = "864200";

  @Test
  @DisplayName(
      "T-BC01-A26 AC-BC01-24 no raw password, OTP code (123456), reset code or email token appears in captured logs, access log rows, events or errors during the A01–A24 flows")
  void noSecretsAnywhere() {
    IdentityHarness iam = new IdentityHarness();
    List<String> errors = new ArrayList<>();
    String log;
    String emailToken;
    try (LogCapture capture = LogCapture.start()) {
      // A01-A09: provisioning and activation (with failures)
      UserAccountId id = iam.givenPendingSeeker(EMAIL, MOBILE);
      collect(errors, iam.createSeeker(EMAIL, "+970599000112"));
      collect(errors, iam.activate(MOBILE, "000000"));
      iam.givenPendingSeeker("x@example.ps", "+970599000114");
      collect(errors, iam.activate(MOBILE, IdentityHarness.CODE));
      // A10-A13: logins, failures, lockout
      collect(errors, iam.logIn(EMAIL, WRONG));
      collect(errors, iam.logIn("nobody@example.ps", WRONG));
      assertSuccess(iam.logIn(EMAIL, PASSWORD));
      // A17/A18/A27: reset and change
      iam.otpCodes.thenReturn(RESET_CODE);
      assertSuccess(iam.bus.send(new RequestPasswordResetCommand(EMAIL)));
      collect(errors, iam.bus.send(new ResetPasswordCommand(EMAIL, "000000", NEXT.toCharArray())));
      assertSuccess(iam.bus.send(new ResetPasswordCommand(EMAIL, RESET_CODE, NEXT.toCharArray())));
      collect(
          errors,
          iam.bus.send(
              new ChangePasswordCommand(
                  TestActors.jobSeeker(id), WRONG.toCharArray(), "weak".toCharArray())));
      // A28: email verification
      assertSuccess(iam.bus.send(new RequestEmailVerificationCommand(TestActors.jobSeeker(id))));
      emailToken =
          RecordingMessageSender.tokenOf(
              iam.sender.last(Kind.EMAIL_VERIFICATION_LINK, EMAIL).link());
      assertSuccess(iam.bus.send(new VerifyEmailCommand(emailToken)));
      collect(errors, iam.bus.send(new VerifyEmailCommand(emailToken)));
      // A14/A15: staff and MFA
      IdentityHarness.Staff staff =
          iam.givenStaffWithSession("editor@jobsite.ps", "+970599100100", Set.of(Role.ADMIN));
      var outcome = iam.logIn(staff.email(), PASSWORD);
      if (outcome.isSuccess()
          && outcome.value()
              instanceof
              org.jobsite.identityaccess.application.command.LogInOutcome.MfaRequired m) {
        collect(errors, iam.bus.send(new VerifyMfaCodeCommand(m.mfaChallengeToken(), MFA_WRONG)));
        assertSuccess(iam.bus.send(new VerifyMfaCodeCommand(m.mfaChallengeToken(), VALID_TOTP)));
      }
      // A20-A24: admin operations and purge
      for (int i = 0; i < 5; i++) {
        collect(errors, iam.logIn(EMAIL, WRONG));
      }
      assertSuccess(iam.identityAdministration.unlockAccount(id, IdentityHarness.ADMIN_ACCOUNT));
      assertSuccess(
          iam.identityAdministration.triggerPasswordReset(id, IdentityHarness.ADMIN_ACCOUNT));
      assertSuccess(iam.deliver(iam.deletionRequested(id)));
      iam.clock.advance(Duration.ofMinutes(60));
      iam.purgeRunner.run();
      log = capture.text();
    }

    List<String> secrets =
        List.of(
            PASSWORD,
            WRONG,
            NEXT,
            IdentityHarness.CODE,
            RESET_CODE,
            MFA_WRONG,
            VALID_TOTP,
            emailToken);
    List<String> accessRows = iam.accessLog.all().stream().map(Object::toString).toList();
    // all accounts (userAccountId filter null)
    List<String> views = iam.accessLogOf(null).stream().map(AccessLogEntryView::toString).toList();
    assertThat(views).isNotEmpty();
    List<String> events = iam.events.events().stream().map(Object::toString).toList();

    for (String secret : secrets) {
      assertThat(log).as("application log output").doesNotContain(secret);
      assertThat(accessRows).as("access log rows").noneMatch(r -> r.contains(secret));
      assertThat(views).as("access log views").noneMatch(r -> r.contains(secret));
      assertThat(events).as("events").noneMatch(r -> r.contains(secret));
      assertThat(errors).as("error codes/messages").noneMatch(r -> r.contains(secret));
    }
  }

  private static void collect(List<String> errors, Result<?> result) {
    if (result.isFailure()) {
      errors.add(result.error().toString());
    }
  }
}
