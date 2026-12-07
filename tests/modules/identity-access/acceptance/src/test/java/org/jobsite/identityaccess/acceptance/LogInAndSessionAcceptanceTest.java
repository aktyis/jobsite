package org.jobsite.identityaccess.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.identityaccess.acceptance.support.IdentityHarness.PASSWORD;
import static org.jobsite.identityaccess.acceptance.support.IdentityHarness.SOURCE_IP;
import static org.jobsite.identityaccess.acceptance.support.IdentityHarness.T0;
import static org.jobsite.identityaccess.acceptance.support.ResultAssertions.assertFailure;
import static org.jobsite.identityaccess.acceptance.support.ResultAssertions.assertSuccess;

import java.time.Duration;
import java.util.List;
import java.util.Set;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Role;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.identityaccess.acceptance.support.FakeExternalIdentityProvider.Issued;
import org.jobsite.identityaccess.acceptance.support.IdentityHarness;
import org.jobsite.identityaccess.application.command.ExtendSessionCommand;
import org.jobsite.identityaccess.application.command.LogInOutcome;
import org.jobsite.identityaccess.application.command.LogOutCommand;
import org.jobsite.identityaccess.application.query.GetCurrentSession;
import org.jobsite.identityaccess.application.query.SessionView;
import org.jobsite.identityaccess.contracts.api.AccessLogEntryView;
import org.jobsite.identityaccess.contracts.events.AccountLocked;
import org.jobsite.identityaccess.domain.model.SessionId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Slice S2 — {@code LogIn} (non-MFA path), {@code LogOut}, {@code ExtendSession}, {@code
 * GetCurrentSession}, lockout (INV-BC01-03, 07, 08, 10, 15; AC-08, 09, 15 (application part), 16,
 * 19, 20, 21 (login/logout/lock part)).
 */
@Tag("BC-01")
class LogInAndSessionAcceptanceTest {

  private static final String EMAIL = "lina@example.ps";
  private static final String MOBILE = "+970599000111";

  private final IdentityHarness iam = new IdentityHarness();

  private Result<SessionView> currentSession(SessionId sid) {
    return iam.bus.ask(new GetCurrentSession(sid));
  }

  @Test
  @DisplayName(
      "T-BC01-A10 AC-BC01-08 a PENDING_ACTIVATION account with the correct password gets IDENTITY_ACCESS_ACCOUNT_NOT_ACTIVATED, no tokens, LOGIN_FAILED logged")
  void pendingAccountCannotLogIn() {
    UserAccountId id = iam.givenPendingSeeker(EMAIL, MOBILE);

    assertFailure(iam.logIn(EMAIL, PASSWORD), "IDENTITY_ACCESS_ACCOUNT_NOT_ACTIVATED");

    assertThat(iam.idp.issued()).isEmpty();
    List<AccessLogEntryView> log = iam.accessLogOf(id);
    assertThat(log)
        .filteredOn(e -> e.eventType().equals("LOGIN_FAILED"))
        .singleElement()
        .satisfies(e -> {
          assertThat(e.outcome()).isEqualTo("FAILURE");
          assertThat(e.sourceIp()).isEqualTo(SOURCE_IP);
          assertThat(e.occurredAt()).isEqualTo(T0);
        });
  }

  @Test
  @DisplayName(
      "T-BC01-A11 AC-BC01-09 AC-BC01-21 an active user logs in by email and by mobile: tokens issued for sub = userAccountId with a new session each, LOGIN_SUCCEEDED logged with time and source IP")
  void logInByEmailAndMobile() {
    UserAccountId id = iam.givenActiveSeeker(EMAIL, MOBILE);

    Result<LogInOutcome> byEmail = iam.logIn(EMAIL, PASSWORD);
    Issued first = iam.idp.lastIssued();
    Result<LogInOutcome> byMobile = iam.logIn(MOBILE, PASSWORD);
    Issued second = iam.idp.lastIssued();

    LogInOutcome.Authenticated a = (LogInOutcome.Authenticated) assertSuccess(byEmail);
    assertThat(a.tokens().accessToken()).isNotBlank();
    assertThat(assertSuccess(byMobile)).isInstanceOf(LogInOutcome.Authenticated.class);
    assertThat(first.userAccountId()).isEqualTo(id);
    assertThat(second.userAccountId()).isEqualTo(id);
    assertThat(first.roles()).containsExactly(Role.JOB_SEEKER);
    assertThat(first.mfaVerified()).isFalse();
    assertThat(first.sessionId()).isNotEqualTo(second.sessionId());
    SessionView session = assertSuccess(currentSession(first.sessionId()));
    assertThat(session.userAccountId()).isEqualTo(id);
    assertThat(session.roles()).containsExactly(Role.JOB_SEEKER);
    assertThat(iam.accessLogOf(id))
        .filteredOn(e -> e.eventType().equals("LOGIN_SUCCEEDED"))
        .hasSize(2)
        .allSatisfy(e -> {
          assertThat(e.userAccountId()).isEqualTo(id);
          assertThat(e.sourceIp()).isEqualTo(SOURCE_IP);
          assertThat(e.outcome()).isEqualTo("SUCCESS");
          assertThat(e.occurredAt()).isEqualTo(T0);
        });
  }

  @Test
  @DisplayName(
      "AC-BC01-21 a failed login with a wrong password is logged as LOGIN_FAILED with user and source IP")
  void wrongPasswordLogged() {
    UserAccountId id = iam.givenActiveSeeker(EMAIL, MOBILE);

    assertFailure(iam.logIn(EMAIL, "Wrong0ne"), "IDENTITY_ACCESS_INVALID_CREDENTIALS");

    assertThat(iam.accessLogOf(id))
        .filteredOn(e -> e.eventType().equals("LOGIN_FAILED"))
        .singleElement()
        .satisfies(e -> {
          assertThat(e.sourceIp()).isEqualTo(SOURCE_IP);
          assertThat(e.outcome()).isEqualTo("FAILURE");
        });
  }

  @Test
  @DisplayName(
      "T-BC01-A12 AC-BC01-19 5 wrong passwords lock the account: AccountLocked(userAccountId, lockedAt) exactly once; the correct password is refused with IDENTITY_ACCESS_ACCOUNT_LOCKED while locked")
  void lockoutAfterFiveFailures() {
    UserAccountId id = iam.givenActiveSeeker(EMAIL, MOBILE);
    iam.events.clear();

    for (int i = 1; i <= 4; i++) {
      assertFailure(iam.logIn(EMAIL, "Wrong0ne"), "IDENTITY_ACCESS_INVALID_CREDENTIALS");
      assertThat(iam.events.eventsOfType(AccountLocked.class)).isEmpty();
    }
    Result<LogInOutcome> fifth = iam.logIn(EMAIL, "Wrong0ne");
    assertThat(fifth.isFailure()).isTrue();
    assertThat(fifth.error().code())
        .isIn("IDENTITY_ACCESS_INVALID_CREDENTIALS", "IDENTITY_ACCESS_ACCOUNT_LOCKED");

    assertThat(iam.events.eventsOfType(AccountLocked.class))
        .containsExactly(new AccountLocked(id, T0));
    assertFailure(iam.logIn(EMAIL, PASSWORD), "IDENTITY_ACCESS_ACCOUNT_LOCKED");
    assertFailure(iam.logIn(MOBILE, PASSWORD), "IDENTITY_ACCESS_ACCOUNT_LOCKED");
    assertThat(iam.events.eventsOfType(AccountLocked.class)).hasSize(1);
    assertThat(iam.idp.issued()).isEmpty();
    assertThat(iam.accessEventTypesOf(id)).contains("ACCOUNT_LOCKED");
  }

  @Test
  @DisplayName(
      "AC-BC01-19 the lock lasts until lockedUntil (15 min): at +14 min still locked, after +15 min the correct password logs in")
  void lockExpires() {
    iam.givenActiveSeeker(EMAIL, MOBILE);
    for (int i = 0; i < 5; i++) {
      iam.logIn(EMAIL, "Wrong0ne");
    }

    iam.clock.advance(Duration.ofMinutes(14));
    assertFailure(iam.logIn(EMAIL, PASSWORD), "IDENTITY_ACCESS_ACCOUNT_LOCKED");
    iam.clock.advance(Duration.ofMinutes(1).plusSeconds(1));
    assertThat(assertSuccess(iam.logIn(EMAIL, PASSWORD)))
        .isInstanceOf(LogInOutcome.Authenticated.class);
  }

  @Test
  @DisplayName(
      "AC-BC01-19 INV-BC01-07 only consecutive failures count: a success resets the counter")
  void successResetsCounter() {
    iam.givenActiveSeeker(EMAIL, MOBILE);
    for (int i = 0; i < 4; i++) {
      iam.logIn(EMAIL, "Wrong0ne");
    }
    assertSuccess(iam.logIn(EMAIL, PASSWORD));
    for (int i = 0; i < 4; i++) {
      assertFailure(iam.logIn(EMAIL, "Wrong0ne"), "IDENTITY_ACCESS_INVALID_CREDENTIALS");
    }

    assertThat(iam.events.eventsOfType(AccountLocked.class)).isEmpty();
    assertSuccess(iam.logIn(EMAIL, PASSWORD));
  }

  @Test
  @DisplayName(
      "T-BC01-A13 AC-BC01-20 INV-BC01-08 unknown login name and wrong password give the identical error (code, message, kind)")
  void unknownLoginSameAsWrongPassword() {
    iam.givenActiveSeeker(EMAIL, MOBILE);

    Result<LogInOutcome> wrongPassword = iam.logIn(EMAIL, "Wrong0ne");
    Result<LogInOutcome> unknownEmail = iam.logIn("nobody@example.ps", "Wrong0ne");
    Result<LogInOutcome> unknownMobile = iam.logIn("+970599999888", "Wrong0ne");

    assertFailure(wrongPassword, "IDENTITY_ACCESS_INVALID_CREDENTIALS");
    assertThat(unknownEmail.error()).isEqualTo(wrongPassword.error());
    assertThat(unknownMobile.error()).isEqualTo(wrongPassword.error());
  }

  @Test
  @DisplayName(
      "T-BC01-A19 AC-BC01-16 ExtendSession moves idleExpiresAt to now + idleTimeout (30 min); GetCurrentSession.warnAt = idleExpiresAt - 120 s")
  void extendSession() {
    iam.givenActiveSeeker(EMAIL, MOBILE);
    SessionId sid = iam.givenSession(EMAIL, PASSWORD);
    assertThat(assertSuccess(currentSession(sid)).idleExpiresAt())
        .isEqualTo(T0.plus(Duration.ofMinutes(30)));

    iam.clock.advance(Duration.ofMinutes(10));
    SessionView extended = assertSuccess(iam.bus.send(new ExtendSessionCommand(sid)));

    assertThat(extended.idleExpiresAt()).isEqualTo(T0.plus(Duration.ofMinutes(40)));
    SessionView current = assertSuccess(currentSession(sid));
    assertThat(current.idleExpiresAt()).isEqualTo(T0.plus(Duration.ofMinutes(40)));
    assertThat(current.warnAt()).isEqualTo(T0.plus(Duration.ofMinutes(40)).minusSeconds(120));
  }

  @Test
  @DisplayName(
      "AC-BC01-15 (application part) INV-BC01-10 a session idle longer than idleTimeout is rejected with IDENTITY_ACCESS_SESSION_EXPIRED (query and extension) and SESSION_EXPIRED is logged")
  void idleSessionExpires() {
    UserAccountId id = iam.givenActiveSeeker(EMAIL, MOBILE);
    SessionId sid = iam.givenSession(EMAIL, PASSWORD);

    iam.clock.advance(Duration.ofMinutes(30).plusSeconds(1));

    assertFailure(currentSession(sid), "IDENTITY_ACCESS_SESSION_EXPIRED");
    assertFailure(iam.bus.send(new ExtendSessionCommand(sid)), "IDENTITY_ACCESS_SESSION_EXPIRED");
    assertThat(iam.accessEventTypesOf(id)).contains("SESSION_EXPIRED");
  }

  @Test
  @DisplayName(
      "AC-BC01-21 LogOut ends the session (later use → IDENTITY_ACCESS_SESSION_EXPIRED) and logs LOGOUT")
  void logOut() {
    UserAccountId id = iam.givenActiveSeeker(EMAIL, MOBILE);
    SessionId sid = iam.givenSession(EMAIL, PASSWORD);

    assertSuccess(iam.bus.send(new LogOutCommand(sid)));

    assertFailure(currentSession(sid), "IDENTITY_ACCESS_SESSION_EXPIRED");
    assertFailure(iam.bus.send(new ExtendSessionCommand(sid)), "IDENTITY_ACCESS_SESSION_EXPIRED");
    assertThat(iam.accessLogOf(id))
        .filteredOn(e -> e.eventType().equals("LOGOUT"))
        .singleElement()
        .satisfies(e -> assertThat(e.userAccountId()).isEqualTo(id));
  }

  @Test
  @DisplayName("AC-BC01-09 a session id that was never issued is rejected (SESSION_EXPIRED)")
  void unknownSession() {
    assertFailure(
        currentSession(
            new SessionId(java.util.UUID.fromString("00000000-0000-4000-b000-00000000beef"))),
        "IDENTITY_ACCESS_SESSION_EXPIRED");
  }

  @Test
  @DisplayName("AC-BC01-09 the session roles are the account's roles (JOB_SEEKER only)")
  void sessionRoles() {
    iam.givenActiveSeeker(EMAIL, MOBILE);
    SessionId sid = iam.givenSession(MOBILE, PASSWORD);

    assertThat(assertSuccess(currentSession(sid)).roles()).isEqualTo(Set.of(Role.JOB_SEEKER));
  }
}
