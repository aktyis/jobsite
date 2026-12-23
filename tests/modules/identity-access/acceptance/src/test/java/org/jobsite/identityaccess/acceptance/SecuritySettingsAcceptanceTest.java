package org.jobsite.identityaccess.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.identityaccess.acceptance.support.IdentityHarness.PASSWORD;
import static org.jobsite.identityaccess.acceptance.support.IdentityHarness.T0;
import static org.jobsite.identityaccess.acceptance.support.ResultAssertions.assertFailure;
import static org.jobsite.identityaccess.acceptance.support.ResultAssertions.assertSuccess;

import java.time.Duration;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.Role;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.buildingblocks.testing.TestActors;
import org.jobsite.identityaccess.acceptance.support.IdentityHarness;
import org.jobsite.identityaccess.acceptance.support.LogCapture;
import org.jobsite.identityaccess.acceptance.support.RecordingMessageSender.Kind;
import org.jobsite.identityaccess.application.command.ChangePasswordCommand;
import org.jobsite.identityaccess.application.command.ExtendSessionCommand;
import org.jobsite.identityaccess.application.command.LogInOutcome;
import org.jobsite.identityaccess.application.command.RequestPasswordResetCommand;
import org.jobsite.identityaccess.application.command.ResetPasswordCommand;
import org.jobsite.identityaccess.application.query.GetPasswordPolicy;
import org.jobsite.identityaccess.application.query.PasswordPolicyView;
import org.jobsite.identityaccess.application.query.SessionView;
import org.jobsite.identityaccess.contracts.api.CreateUserAccountRequest;
import org.jobsite.identityaccess.contracts.events.AccountLocked;
import org.jobsite.identityaccess.contracts.events.AccountType;
import org.jobsite.identityaccess.domain.model.SessionId;
import org.jobsite.jobseekerprofile.contracts.events.SeekerDataPurged;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Slice S9 — security settings from {@code SystemSettingChanged} (#39) delivered to the IAM
 * subscriber (INV-BC01-02; AC-13, 40).
 */
@Tag("BC-01")
class SecuritySettingsAcceptanceTest {

  private static final String EMAIL = "lina@example.ps";
  private static final String MOBILE = "+970599000111";

  private final IdentityHarness iam = new IdentityHarness();

  private PasswordPolicyView policy() {
    return assertSuccess(iam.bus.ask(new GetPasswordPolicy()));
  }

  @Test
  @DisplayName(
      "T-BC01-A16 AC-BC01-13 AC-BC01-40 password-min-length = 12 via #39: a 10-char password is rejected at creation; an existing account still logs in with its 8-char password")
  void minLengthChange() {
    iam.givenActiveSeeker(EMAIL, MOBILE);

    assertSuccess(iam.changeSetting("identity-access.password-min-length", "12"));

    assertThat(policy().minLength()).isEqualTo(12);
    assertFailure(
        iam.identityProvider.createUserAccount(
            new CreateUserAccountRequest(
                AccountType.SEEKER,
                Role.JOB_SEEKER,
                "new@example.ps",
                "+970599000112",
                "Abcdefgh12".toCharArray(),
                Language.AR)),
        "IDENTITY_ACCESS_PASSWORD_POLICY_VIOLATION");
    assertThat(assertSuccess(iam.logIn(EMAIL, PASSWORD)))
        .isInstanceOf(LogInOutcome.Authenticated.class);
  }

  @Test
  @DisplayName("AC-BC01-13 a changed rule applies to the next password change and reset as well")
  void changedRuleAppliesToChangeAndReset() {
    UserAccountId id = iam.givenActiveSeeker(EMAIL, MOBILE);
    assertSuccess(iam.changeSetting("identity-access.password-require-symbol", "true"));

    assertFailure(
        iam.bus.send(
            new ChangePasswordCommand(
                TestActors.jobSeeker(id), PASSWORD.toCharArray(), "N3wSecret".toCharArray())),
        "IDENTITY_ACCESS_PASSWORD_POLICY_VIOLATION");
    assertSuccess(iam.bus.send(new RequestPasswordResetCommand(EMAIL)));
    String code = iam.sender.last(Kind.PASSWORD_RESET_SMS, MOBILE).code();
    assertFailure(
        iam.bus.send(new ResetPasswordCommand(EMAIL, code, "N3wSecret".toCharArray())),
        "IDENTITY_ACCESS_PASSWORD_POLICY_VIOLATION");
    assertSuccess(
        iam.bus.send(
            new ChangePasswordCommand(
                TestActors.jobSeeker(id), PASSWORD.toCharArray(), "N3wSecret!".toCharArray())));
    assertThat(policy().requireSymbol()).isTrue();
  }

  @Test
  @DisplayName(
      "AC-BC01-40 lockout-max-failed-attempts = 3 via #39 locks after the 3rd failed login")
  void lockoutThresholdChange() {
    UserAccountId id = iam.givenActiveSeeker(EMAIL, MOBILE);
    assertSuccess(iam.changeSetting("identity-access.lockout-max-failed-attempts", "3"));

    for (int i = 0; i < 3; i++) {
      iam.logIn(EMAIL, "Wrong0ne");
    }

    assertThat(iam.events.eventsOfType(AccountLocked.class))
        .singleElement()
        .satisfies(e -> assertThat(e.userAccountId()).isEqualTo(id));
    assertFailure(iam.logIn(EMAIL, PASSWORD), "IDENTITY_ACCESS_ACCOUNT_LOCKED");
  }

  @Test
  @DisplayName(
      "AC-BC01-40 session-timeout-minutes = 10 via #39 applies to the next session extension")
  void sessionTimeoutChange() {
    iam.givenActiveSeeker(EMAIL, MOBILE);
    SessionId sid = iam.givenSession(EMAIL, PASSWORD);
    assertSuccess(iam.changeSetting("identity-access.session-timeout-minutes", "10"));

    SessionView extended = assertSuccess(iam.bus.send(new ExtendSessionCommand(sid)));

    assertThat(extended.idleExpiresAt()).isEqualTo(T0.plus(Duration.ofMinutes(10)));
  }

  @Test
  @DisplayName(
      "T-BC01-A36 AC-BC01-40 deletion-contact-grace-minutes = 5: a new #8 is purged at now + 5 min; an account already PURGE_PENDING keeps its due time")
  void graceChange() {
    UserAccountId early = iam.givenActiveSeeker("early@example.ps", "+970599000113");
    UserAccountId seeker = iam.givenActiveSeeker(EMAIL, MOBILE);
    assertSuccess(iam.deliver(iam.deletionRequested(early)));

    assertSuccess(iam.changeSetting("identity-access.deletion-contact-grace-minutes", "5"));
    assertSuccess(iam.deliver(iam.deletionRequested(seeker)));

    iam.clock.set(T0.plus(Duration.ofMinutes(4)));
    iam.purgeRunner.run();
    assertThat(iam.events.eventsOfType(SeekerDataPurged.class)).isEmpty();

    iam.clock.set(T0.plus(Duration.ofMinutes(5)));
    iam.purgeRunner.run();
    assertThat(iam.events.eventsOfType(SeekerDataPurged.class))
        .extracting(e -> e.jobSeekerId().value())
        .containsExactly(seeker.value());
    assertThat(iam.contactLookup.findContact(early)).isPresent();

    iam.clock.set(T0.plus(Duration.ofMinutes(60)));
    iam.purgeRunner.run();
    assertThat(iam.events.eventsOfType(SeekerDataPurged.class)).hasSize(2);
  }

  @Test
  @DisplayName(
      "T-BC01-A37 AC-BC01-40 a key of another module is ignored; an invalid identity-access value is logged as IDENTITY_ACCESS_SETTING_INVALID and the previous value is kept; both deliveries succeed")
  void invalidAndForeignSettings() {
    String log;
    try (LogCapture capture = LogCapture.start()) {
      assertSuccess(iam.changeSetting("cv-job-analysis.low-confidence-threshold", "60"));
      assertSuccess(iam.changeSetting("identity-access.password-min-length", "abc"));
      log = capture.text();
    }

    assertThat(policy().minLength()).isEqualTo(8);
    assertThat(iam.settings.value("identity-access.password-min-length")).isEqualTo("8");
    assertThat(iam.settings.value("cv-job-analysis.low-confidence-threshold")).isNull();
    assertThat(log).contains("IDENTITY_ACCESS_SETTING_INVALID");
  }

  @Test
  @DisplayName(
      "AC-BC01-40 an out-of-range value (password-min-length = 7, lockout 0) is rejected and the previous value kept")
  void outOfRangeSettings() {
    assertSuccess(iam.changeSetting("identity-access.password-min-length", "7"));
    assertSuccess(iam.changeSetting("identity-access.password-min-length", "65"));
    assertSuccess(iam.changeSetting("identity-access.lockout-max-failed-attempts", "0"));
    assertSuccess(iam.changeSetting("identity-access.password-require-digit", "maybe"));

    assertThat(policy()).isEqualTo(new PasswordPolicyView(8, true, true, true, false));
    assertThat(iam.settings.value("identity-access.lockout-max-failed-attempts")).isEqualTo("5");
  }

  @Test
  @DisplayName("§8.2 an unknown identity-access.* key is ignored and the delivery succeeds")
  void unknownIdentityKey() {
    assertSuccess(iam.changeSetting("identity-access.no-such-setting", "1"));

    assertThat(iam.settings.value("identity-access.no-such-setting")).isNull();
    assertThat(policy()).isEqualTo(new PasswordPolicyView(8, true, true, true, false));
  }
}
