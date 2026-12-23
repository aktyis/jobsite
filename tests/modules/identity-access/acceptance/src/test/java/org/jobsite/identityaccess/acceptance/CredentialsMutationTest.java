package org.jobsite.identityaccess.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.identityaccess.acceptance.support.IdentityHarness.CODE;
import static org.jobsite.identityaccess.acceptance.support.IdentityHarness.NEW_PASSWORD;
import static org.jobsite.identityaccess.acceptance.support.IdentityHarness.PASSWORD;
import static org.jobsite.identityaccess.acceptance.support.ResultAssertions.assertFailure;
import static org.jobsite.identityaccess.acceptance.support.ResultAssertions.assertSuccess;

import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.buildingblocks.testing.TestActors;
import org.jobsite.identityaccess.acceptance.support.IdentityHarness;
import org.jobsite.identityaccess.acceptance.support.RecordingMessageSender.Kind;
import org.jobsite.identityaccess.application.command.ChangePasswordCommand;
import org.jobsite.identityaccess.application.command.LogInOutcome;
import org.jobsite.identityaccess.application.command.RequestPasswordResetCommand;
import org.jobsite.identityaccess.application.command.ResetPasswordCommand;
import org.jobsite.identityaccess.application.query.GetCurrentSession;
import org.jobsite.identityaccess.domain.model.SessionId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Mutation-kill tests T3 ({@code build/reviews/BC-01.mutation.md}): reset and change side effects
 * (INV-BC01-05 attempts, INV-BC01-15 OTP_FAILED row, code review S4: a reset ends every session and
 * lifts a lock; a change ends the user's other sessions).
 */
@Tag("BC-01")
class CredentialsMutationTest {

  private static final String EMAIL = "lina@example.ps";
  private static final String MOBILE = "+970599000111";

  private final IdentityHarness iam = new IdentityHarness();

  private Result<Void> reset(String code, String newPassword) {
    return iam.bus.send(new ResetPasswordCommand(EMAIL, code, newPassword.toCharArray()));
  }

  @Test
  @DisplayName(
      "T3 INV-BC01-15 a wrong reset code logs exactly one OTP_FAILED with detail IDENTITY_ACCESS_RESET_CODE_INVALID")
  void wrongResetCodeLogged() {
    UserAccountId id = iam.givenActiveSeeker(EMAIL, MOBILE);
    assertSuccess(iam.bus.send(new RequestPasswordResetCommand(EMAIL)));

    assertFailure(reset("000000", NEW_PASSWORD), "IDENTITY_ACCESS_RESET_CODE_INVALID");

    assertThat(iam.accessLogOf(id))
        .filteredOn(e -> e.eventType().equals("OTP_FAILED"))
        .singleElement()
        .satisfies(e -> {
          assertThat(e.outcome()).isEqualTo("FAILURE");
          assertThat(e.detailCode()).isEqualTo("IDENTITY_ACCESS_RESET_CODE_INVALID");
          assertThat(e.userAccountId()).isEqualTo(id);
        });
  }

  @Test
  @DisplayName(
      "T3 INV-BC01-05 after maxAttempts (5) wrong reset codes the challenge is invalidated: the correct code gives RESET_CODE_INVALID")
  void resetAttemptsExhausted() {
    UserAccountId id = iam.givenActiveSeeker(EMAIL, MOBILE);
    assertSuccess(iam.bus.send(new RequestPasswordResetCommand(EMAIL)));

    for (int i = 0; i < 5; i++) {
      assertFailure(reset("00000" + i, NEW_PASSWORD), "IDENTITY_ACCESS_RESET_CODE_INVALID");
    }

    assertFailure(reset(CODE, NEW_PASSWORD), "IDENTITY_ACCESS_RESET_CODE_INVALID");
    assertSuccess(iam.logIn(EMAIL, PASSWORD));
    assertThat(iam.accessEventTypesOf(id)).filteredOn("OTP_FAILED"::equals).hasSize(5);
  }

  @Test
  @DisplayName(
      "T3 S4 resetting the password of a LOCKED account lifts the lock (new password logs in at once) and ends every session opened before the reset")
  void resetLiftsLockAndEndsSessions() {
    UserAccountId id = iam.givenActiveSeeker(EMAIL, MOBILE);
    SessionId s1 = iam.givenSession(EMAIL, PASSWORD);
    SessionId s2 = iam.givenSession(MOBILE, PASSWORD);
    for (int i = 0; i < 5; i++) {
      iam.logIn(EMAIL, "Wrong0ne");
    }
    assertFailure(iam.logIn(EMAIL, PASSWORD), "IDENTITY_ACCESS_ACCOUNT_LOCKED");
    assertSuccess(iam.bus.send(new RequestPasswordResetCommand(EMAIL)));

    assertSuccess(reset(iam.sender.last(Kind.PASSWORD_RESET_SMS, MOBILE).code(), NEW_PASSWORD));

    assertThat(assertSuccess(iam.logIn(EMAIL, NEW_PASSWORD)))
        .isInstanceOf(LogInOutcome.Authenticated.class);
    assertFailure(iam.bus.ask(new GetCurrentSession(s1)), "IDENTITY_ACCESS_SESSION_EXPIRED");
    assertFailure(iam.bus.ask(new GetCurrentSession(s2)), "IDENTITY_ACCESS_SESSION_EXPIRED");
    assertThat(iam.idp.sessionRevocations()).contains(id);
  }

  @Test
  @DisplayName(
      "T3 S4 ChangePassword keeps the caller's session (currentSessionRef) and ends the user's other open sessions")
  void changeEndsOtherSessions() {
    UserAccountId id = iam.givenActiveSeeker(EMAIL, MOBILE);
    SessionId s1 = iam.givenSession(EMAIL, PASSWORD);
    SessionId s2 = iam.givenSession(MOBILE, PASSWORD);

    assertSuccess(
        iam.bus.send(
            new ChangePasswordCommand(
                TestActors.jobSeeker(id),
                PASSWORD.toCharArray(),
                NEW_PASSWORD.toCharArray(),
                s1.value().toString())));

    assertSuccess(iam.bus.ask(new GetCurrentSession(s1)));
    assertFailure(iam.bus.ask(new GetCurrentSession(s2)), "IDENTITY_ACCESS_SESSION_EXPIRED");
  }
}
