package org.jobsite.identityaccess.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.identityaccess.acceptance.support.IdentityHarness.ADMIN_ACCOUNT;
import static org.jobsite.identityaccess.acceptance.support.IdentityHarness.NEW_PASSWORD;
import static org.jobsite.identityaccess.acceptance.support.IdentityHarness.PASSWORD;
import static org.jobsite.identityaccess.acceptance.support.IdentityHarness.T0;
import static org.jobsite.identityaccess.acceptance.support.ResultAssertions.assertFailure;
import static org.jobsite.identityaccess.acceptance.support.ResultAssertions.assertSuccess;

import java.time.Duration;
import java.util.List;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.buildingblocks.testing.TestActors;
import org.jobsite.identityaccess.acceptance.support.IdentityHarness;
import org.jobsite.identityaccess.acceptance.support.RecordingMessageSender.Kind;
import org.jobsite.identityaccess.application.command.ChangePasswordCommand;
import org.jobsite.identityaccess.application.command.LogInOutcome;
import org.jobsite.identityaccess.application.query.GetCurrentSession;
import org.jobsite.identityaccess.contracts.api.AccessLogEntryView;
import org.jobsite.identityaccess.domain.model.SessionId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Slice S5 — admin recovery operations of the {@code IdentityProvider} Java API used by BC-14:
 * unlock, admin-triggered reset, disable/enable, recent access history (INV-BC01-15, 16; AC-25, 26,
 * 36; Saga 6 step 4 / Saga 7 idempotency).
 */
@Tag("BC-01")
class AdminRecoveryAcceptanceTest {

  private static final String EMAIL = "lina@example.ps";
  private static final String MOBILE = "+970599000111";

  private final IdentityHarness iam = new IdentityHarness();

  private void lockByFailedLogins() {
    for (int i = 0; i < 5; i++) {
      iam.logIn(EMAIL, "Wrong0ne");
    }
    assertFailure(iam.logIn(EMAIL, PASSWORD), "IDENTITY_ACCESS_ACCOUNT_LOCKED");
  }

  @Test
  @DisplayName(
      "T-BC01-A20 AC-BC01-25 unlockAccount(target, admin) takes effect at once (login works) and logs ACCOUNT_UNLOCKED with the admin as actor")
  void unlock() {
    UserAccountId id = iam.givenActiveSeeker(EMAIL, MOBILE);
    lockByFailedLogins();

    assertSuccess(iam.identityAdministration.unlockAccount(id, ADMIN_ACCOUNT));

    assertThat(assertSuccess(iam.logIn(EMAIL, PASSWORD)))
        .isInstanceOf(LogInOutcome.Authenticated.class);
    assertThat(iam.accessLogOf(id))
        .filteredOn(e -> e.eventType().equals("ACCOUNT_UNLOCKED"))
        .singleElement()
        .satisfies(e -> {
          assertThat(e.actorId()).isEqualTo(ADMIN_ACCOUNT);
          assertThat(e.userAccountId()).isEqualTo(id);
        });
  }

  @Test
  @DisplayName(
      "§9.3 unlockAccount for an unknown account returns IDENTITY_ACCESS_ACCOUNT_NOT_FOUND")
  void unlockUnknown() {
    assertFailure(
        iam.identityAdministration.unlockAccount(IdentityHarness.unknownAccount(), ADMIN_ACCOUNT),
        "IDENTITY_ACCESS_ACCOUNT_NOT_FOUND");
  }

  @Test
  @DisplayName(
      "T-BC01-A21 AC-BC01-25 triggerPasswordReset(target, admin) sends a reset SMS at once (the code resets the password) and logs PASSWORD_RESET_TRIGGERED_BY_ADMIN with the admin as actor")
  void adminTriggeredReset() {
    UserAccountId id = iam.givenActiveSeeker(EMAIL, MOBILE);
    iam.sender.clear();

    assertSuccess(iam.identityAdministration.triggerPasswordReset(id, ADMIN_ACCOUNT));

    assertThat(iam.sender.ofKindTo(Kind.PASSWORD_RESET_SMS, MOBILE)).hasSize(1);
    iam.givenPasswordSetWithSmsCode(EMAIL, MOBILE, NEW_PASSWORD);
    assertSuccess(iam.logIn(EMAIL, NEW_PASSWORD));
    assertThat(iam.accessLogOf(id))
        .filteredOn(e -> e.eventType().equals("PASSWORD_RESET_TRIGGERED_BY_ADMIN"))
        .singleElement()
        .satisfies(e -> assertThat(e.actorId()).isEqualTo(ADMIN_ACCOUNT));
  }

  @Test
  @DisplayName(
      "§10 triggerPasswordReset for an unknown account returns IDENTITY_ACCESS_ACCOUNT_NOT_FOUND")
  void adminResetUnknown() {
    assertFailure(
        iam.identityAdministration.triggerPasswordReset(
            IdentityHarness.unknownAccount(), ADMIN_ACCOUNT),
        "IDENTITY_ACCESS_ACCOUNT_NOT_FOUND");
    assertThat(iam.sender.all()).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC01-A32 AC-BC01-36 disableUserAccount ends open sessions, disables the IdP user, blocks login (ACCOUNT_DISABLED) and logs ACCOUNT_DISABLED; enableUserAccount restores login and logs ACCOUNT_ENABLED")
  void disableAndEnable() {
    UserAccountId id = iam.givenActiveSeeker(EMAIL, MOBILE);
    SessionId sid = iam.givenSession(EMAIL, PASSWORD);

    assertSuccess(iam.identityAdministration.disableUserAccount(id, ADMIN_ACCOUNT, "BANNED"));

    assertFailure(iam.bus.ask(new GetCurrentSession(sid)), "IDENTITY_ACCESS_SESSION_EXPIRED");
    assertThat(iam.idp.isDisabled(id)).isTrue();
    assertThat(iam.idp.sessionRevocations()).contains(id);
    assertFailure(iam.logIn(EMAIL, PASSWORD), "IDENTITY_ACCESS_ACCOUNT_DISABLED");
    assertThat(iam.accessLogOf(id))
        .filteredOn(e -> e.eventType().equals("ACCOUNT_DISABLED"))
        .singleElement()
        .satisfies(e -> assertThat(e.actorId()).isEqualTo(ADMIN_ACCOUNT));

    assertSuccess(iam.identityAdministration.enableUserAccount(id, ADMIN_ACCOUNT));

    assertThat(iam.idp.isDisabled(id)).isFalse();
    assertThat(assertSuccess(iam.logIn(EMAIL, PASSWORD)))
        .isInstanceOf(LogInOutcome.Authenticated.class);
    assertThat(iam.accessLogOf(id))
        .filteredOn(e -> e.eventType().equals("ACCOUNT_ENABLED"))
        .singleElement()
        .satisfies(e -> assertThat(e.actorId()).isEqualTo(ADMIN_ACCOUNT));
  }

  @Test
  @DisplayName(
      "T-BC01-A32 AC-BC01-36 disable on a DISABLED account and enable on an ACTIVE account succeed without change (BC-14 retrier, Q-SAGA-03)")
  void disableEnableIdempotent() {
    UserAccountId id = iam.givenActiveSeeker(EMAIL, MOBILE);

    assertSuccess(iam.identityAdministration.enableUserAccount(id, ADMIN_ACCOUNT));
    assertSuccess(iam.logIn(EMAIL, PASSWORD));
    assertSuccess(iam.identityAdministration.disableUserAccount(id, ADMIN_ACCOUNT, "BANNED"));
    assertSuccess(iam.identityAdministration.disableUserAccount(id, ADMIN_ACCOUNT, "BANNED"));

    assertFailure(iam.logIn(EMAIL, PASSWORD), "IDENTITY_ACCESS_ACCOUNT_DISABLED");
    assertThat(iam.idp.isDisabled(id)).isTrue();
  }

  @Test
  @DisplayName(
      "AC-BC01-36 a LOCKED account can be disabled; after enable the account is active again")
  void disableLocked() {
    UserAccountId id = iam.givenActiveSeeker(EMAIL, MOBILE);
    lockByFailedLogins();

    assertSuccess(iam.identityAdministration.disableUserAccount(id, ADMIN_ACCOUNT, "BANNED"));
    assertFailure(iam.logIn(EMAIL, PASSWORD), "IDENTITY_ACCESS_ACCOUNT_DISABLED");
    assertSuccess(iam.identityAdministration.enableUserAccount(id, ADMIN_ACCOUNT));
    assertThat(assertSuccess(iam.logIn(EMAIL, PASSWORD)))
        .isInstanceOf(LogInOutcome.Authenticated.class);
  }

  @Test
  @DisplayName(
      "§10 disable/enable on a PENDING_ACTIVATION account returns IDENTITY_ACCESS_INVALID_TRANSITION; unknown → IDENTITY_ACCESS_ACCOUNT_NOT_FOUND")
  void disableEnableErrors() {
    UserAccountId pending = iam.givenPendingSeeker(EMAIL, MOBILE);

    assertFailure(
        iam.identityAdministration.disableUserAccount(pending, ADMIN_ACCOUNT, "BANNED"),
        "IDENTITY_ACCESS_INVALID_TRANSITION");
    assertFailure(
        iam.identityAdministration.enableUserAccount(pending, ADMIN_ACCOUNT),
        "IDENTITY_ACCESS_INVALID_TRANSITION");
    assertFailure(
        iam.identityAdministration.disableUserAccount(
            IdentityHarness.unknownAccount(), ADMIN_ACCOUNT, "BANNED"),
        "IDENTITY_ACCESS_ACCOUNT_NOT_FOUND");
    assertFailure(
        iam.identityAdministration.enableUserAccount(
            IdentityHarness.unknownAccount(), ADMIN_ACCOUNT),
        "IDENTITY_ACCESS_ACCOUNT_NOT_FOUND");
  }

  @Test
  @DisplayName(
      "Saga 7 (Q-SAGA-03) disableUserAccount with the IdP unavailable returns IDENTITY_ACCESS_PROVIDER_UNAVAILABLE (retried by BC-14)")
  void disableProviderUnavailable() {
    UserAccountId id = iam.givenActiveSeeker(EMAIL, MOBILE);
    iam.idp.setUnavailable(true);

    assertFailure(
        iam.identityAdministration.disableUserAccount(id, ADMIN_ACCOUNT, "BANNED"),
        "IDENTITY_ACCESS_PROVIDER_UNAVAILABLE");
    iam.idp.setUnavailable(false);
    assertSuccess(iam.logIn(EMAIL, PASSWORD));
  }

  @Test
  @DisplayName(
      "AC-BC01-26 recentAccessHistory(user, n) returns the last n login entries, newest first, without other entry types")
  void recentAccessHistory() {
    UserAccountId id = iam.givenActiveSeeker(EMAIL, MOBILE);
    iam.clock.set(T0.plus(Duration.ofMinutes(1)));
    assertSuccess(iam.logIn(EMAIL, PASSWORD));
    iam.clock.set(T0.plus(Duration.ofMinutes(2)));
    assertFailure(iam.logIn(EMAIL, "Wrong0ne"), "IDENTITY_ACCESS_INVALID_CREDENTIALS");
    iam.clock.set(T0.plus(Duration.ofMinutes(3)));
    assertFailure(iam.logIn(EMAIL, "Wrong1ne"), "IDENTITY_ACCESS_INVALID_CREDENTIALS");
    iam.clock.set(T0.plus(Duration.ofMinutes(4)));
    assertSuccess(iam.logIn(EMAIL, PASSWORD));
    iam.clock.set(T0.plus(Duration.ofMinutes(5)));
    assertSuccess(
        iam.bus.send(
            new ChangePasswordCommand(
                TestActors.jobSeeker(id), PASSWORD.toCharArray(), NEW_PASSWORD.toCharArray())));

    List<AccessLogEntryView> history = iam.identityAdministration.recentAccessHistory(id, 3);

    assertThat(history)
        .extracting(AccessLogEntryView::eventType)
        .containsExactly("LOGIN_SUCCEEDED", "LOGIN_FAILED", "LOGIN_FAILED");
    assertThat(history)
        .extracting(AccessLogEntryView::occurredAt)
        .containsExactly(
            T0.plus(Duration.ofMinutes(4)),
            T0.plus(Duration.ofMinutes(3)),
            T0.plus(Duration.ofMinutes(2)));
    assertThat(history).allSatisfy(e -> assertThat(e.userAccountId()).isEqualTo(id));
    assertThat(iam.identityAdministration.recentAccessHistory(id, 10))
        .extracting(AccessLogEntryView::eventType)
        .containsExactly("LOGIN_SUCCEEDED", "LOGIN_FAILED", "LOGIN_FAILED", "LOGIN_SUCCEEDED");
  }

  @Test
  @DisplayName("AC-BC01-26 recentAccessHistory includes the lockout entry")
  void recentAccessHistoryWithLockout() {
    UserAccountId id = iam.givenActiveSeeker(EMAIL, MOBILE);
    lockByFailedLogins();

    assertThat(iam.identityAdministration.recentAccessHistory(id, 20))
        .extracting(AccessLogEntryView::eventType)
        .contains("ACCOUNT_LOCKED", "LOGIN_FAILED")
        .doesNotContain("OTP_VERIFIED");
  }
}
