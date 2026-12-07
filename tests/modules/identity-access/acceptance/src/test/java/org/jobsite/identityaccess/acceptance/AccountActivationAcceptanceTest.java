package org.jobsite.identityaccess.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.identityaccess.acceptance.support.IdentityHarness.CODE;
import static org.jobsite.identityaccess.acceptance.support.IdentityHarness.T0;
import static org.jobsite.identityaccess.acceptance.support.ResultAssertions.assertFailure;
import static org.jobsite.identityaccess.acceptance.support.ResultAssertions.assertSuccess;

import java.time.Duration;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Role;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.identityaccess.acceptance.support.IdentityHarness;
import org.jobsite.identityaccess.acceptance.support.RecordingMessageSender.Kind;
import org.jobsite.identityaccess.application.command.LogInOutcome;
import org.jobsite.identityaccess.application.command.ResendActivationCodeCommand;
import org.jobsite.identityaccess.contracts.events.AccountType;
import org.jobsite.identityaccess.contracts.events.UserAccountActivated;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Slice S1 — {@code VerifyActivationCode} (worked slice §14.1) and {@code ResendActivationCode}
 * (INV-BC01-04, 05, 06, 08; AC-04, 05, 06, 07).
 */
@Tag("BC-01")
class AccountActivationAcceptanceTest {

  private static final String EMAIL = "lina@example.ps";
  private static final String MOBILE = "+970599000111";

  private final IdentityHarness iam = new IdentityHarness();

  private Result<Void> resend(String mobile) {
    return iam.bus.send(new ResendActivationCodeCommand(mobile));
  }

  @Test
  @DisplayName(
      "T-BC01-A05 AC-BC01-04 a correct code activates: ACTIVE, mobileVerified, UserAccountActivated(id, SEEKER, now) with aggregateId = userAccountId")
  void correctCodeActivates() {
    UserAccountId id = iam.givenPendingSeeker(EMAIL, MOBILE);
    iam.clock.advance(Duration.ofMinutes(1));

    assertSuccess(iam.activate(MOBILE, CODE));

    assertThat(iam.events.eventsOfType(UserAccountActivated.class))
        .containsExactly(new UserAccountActivated(id, AccountType.SEEKER, T0.plusSeconds(60)));
    assertThat(iam.events.events()).hasSize(1);
    assertThat(iam.events.eventsOfType(UserAccountActivated.class).get(0).aggregateId())
        .isEqualTo(id.value().toString());
    assertThat(iam.contactLookup.findContact(id).orElseThrow().mobileVerified()).isTrue();
    assertThat(iam.logIn(EMAIL, IdentityHarness.PASSWORD).value())
        .isInstanceOf(LogInOutcome.Authenticated.class);
    assertThat(iam.accessEventTypesOf(id)).contains("OTP_VERIFIED");
  }

  @Test
  @DisplayName(
      "T-BC01-A05 AC-BC01-04 an EMPLOYER account activation publishes accountType EMPLOYER (US-29 AC2)")
  void employerActivation() {
    UserAccountId id =
        iam.givenActiveEmployer("owner@example.ps", "+972569000222", Role.EMPLOYER_OWNER);

    assertThat(iam.events.eventsOfType(UserAccountActivated.class))
        .singleElement()
        .satisfies(e -> {
          assertThat(e.userAccountId()).isEqualTo(id);
          assertThat(e.accountType()).isEqualTo(AccountType.EMPLOYER);
        });
  }

  @Test
  @DisplayName(
      "T-BC01-A06 AC-BC01-05 a wrong code returns IDENTITY_ACCESS_OTP_INVALID, no event, account stays pending")
  void wrongCode() {
    UserAccountId id = iam.givenPendingSeeker(EMAIL, MOBILE);

    assertFailure(iam.activate(MOBILE, "000000"), "IDENTITY_ACCESS_OTP_INVALID");

    assertThat(iam.events.events()).isEmpty();
    assertFailure(
        iam.logIn(EMAIL, IdentityHarness.PASSWORD), "IDENTITY_ACCESS_ACCOUNT_NOT_ACTIVATED");
    assertThat(iam.accessEventTypesOf(id)).contains("OTP_FAILED");
  }

  @Test
  @DisplayName(
      "T-BC01-A06 AC-BC01-05 wrong codes count attempts: the 5th wrong code returns OTP_ATTEMPTS_EXCEEDED and the challenge is invalidated, so even the right code then fails until a new one is requested")
  void attemptsExceeded() {
    iam.givenPendingSeeker(EMAIL, MOBILE);

    for (int i = 1; i <= 4; i++) {
      assertFailure(iam.activate(MOBILE, "00000" + i), "IDENTITY_ACCESS_OTP_INVALID");
    }
    assertFailure(iam.activate(MOBILE, "000005"), "IDENTITY_ACCESS_OTP_ATTEMPTS_EXCEEDED");
    assertFailure(iam.activate(MOBILE, CODE), "IDENTITY_ACCESS_OTP_INVALID");
    assertThat(iam.events.events()).isEmpty();

    iam.clock.advance(Duration.ofSeconds(61));
    iam.otpCodes.thenReturn("246810");
    assertSuccess(resend(MOBILE));
    assertSuccess(iam.activate(MOBILE, "246810"));
    assertThat(iam.events.eventsOfType(UserAccountActivated.class)).hasSize(1);
  }

  @Test
  @DisplayName(
      "T-BC01-A07 AC-BC01-05 INV-BC01-08 an unknown mobile returns exactly the same error as a wrong code")
  void unknownMobileSameAsWrongCode() {
    iam.givenPendingSeeker(EMAIL, MOBILE);

    Result<Void> wrong = iam.activate(MOBILE, "000000");
    Result<Void> unknown = iam.activate("+970599999888", CODE);
    Result<Void> malformed = iam.activate("not-a-mobile", CODE);

    assertFailure(unknown, "IDENTITY_ACCESS_OTP_INVALID");
    assertThat(unknown.error()).isEqualTo(wrong.error());
    assertThat(malformed.error()).isEqualTo(wrong.error());
  }

  @Test
  @DisplayName(
      "AC-BC01-06 an expired code returns IDENTITY_ACCESS_OTP_EXPIRED and does not activate")
  void expiredCode() {
    iam.givenPendingSeeker(EMAIL, MOBILE);
    iam.clock.advance(Duration.ofMinutes(5).plusSeconds(1));

    assertFailure(iam.activate(MOBILE, CODE), "IDENTITY_ACCESS_OTP_EXPIRED");
    assertThat(iam.events.events()).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC01-A08 AC-BC01-06 resend after expiry invalidates the old code and sends a new SMS; the new code activates")
  void resendAfterExpiry() {
    iam.givenPendingSeeker(EMAIL, MOBILE);
    iam.clock.advance(Duration.ofMinutes(6));
    iam.sender.clear();
    iam.otpCodes.thenReturn("234567");

    assertSuccess(resend(MOBILE));

    assertThat(iam.sender.ofKindTo(Kind.ACTIVATION_SMS, MOBILE))
        .singleElement()
        .satisfies(s -> assertThat(s.code()).isEqualTo("234567"));
    assertFailure(iam.activate(MOBILE, CODE), "IDENTITY_ACCESS_OTP_INVALID");
    assertSuccess(iam.activate(MOBILE, "234567"));
  }

  @Test
  @DisplayName(
      "AC-BC01-06 INV-BC01-05 a resend before expiry also invalidates the previous code (one OPEN challenge per purpose)")
  void resendInvalidatesOpenCode() {
    UserAccountId id = iam.givenPendingSeeker(EMAIL, MOBILE);
    iam.clock.advance(Duration.ofSeconds(61));
    iam.otpCodes.thenReturn("234567");

    assertSuccess(resend(MOBILE));

    assertThat(iam.otpChallenges.openOf(id)).hasSize(1);
    assertFailure(iam.activate(MOBILE, CODE), "IDENTITY_ACCESS_OTP_INVALID");
    assertSuccess(iam.activate(MOBILE, "234567"));
  }

  @Test
  @DisplayName(
      "T-BC01-A09 AC-BC01-07 a resend within resendMinInterval (60 s) returns IDENTITY_ACCESS_OTP_RESEND_RATE_LIMITED and sends nothing")
  void resendTooSoon() {
    iam.givenPendingSeeker(EMAIL, MOBILE);
    iam.clock.advance(Duration.ofSeconds(30));
    iam.sender.clear();

    assertFailure(resend(MOBILE), "IDENTITY_ACCESS_OTP_RESEND_RATE_LIMITED");
    assertThat(iam.sender.all()).isEmpty();
    // the open code still works
    assertSuccess(iam.activate(MOBILE, CODE));
  }

  @Test
  @DisplayName(
      "AC-BC01-07 INV-BC01-06 at most maxResendsPerHour (5) codes are issued per hour, the registration code included; after an hour resends work again")
  void resendHourlyLimit() {
    iam.givenPendingSeeker(EMAIL, MOBILE); // issue 1 at T0
    for (int i = 2; i <= 5; i++) {
      iam.clock.advance(Duration.ofSeconds(61));
      assertSuccess(resend(MOBILE));
    }
    iam.clock.advance(Duration.ofSeconds(61));

    assertFailure(resend(MOBILE), "IDENTITY_ACCESS_OTP_RESEND_RATE_LIMITED");

    iam.clock.set(T0.plus(Duration.ofHours(1)).plusSeconds(62));
    assertSuccess(resend(MOBILE));
  }

  @Test
  @DisplayName(
      "INV-BC01-08 a resend for an unknown mobile succeeds and sends nothing (no account oracle)")
  void resendUnknownMobile() {
    assertSuccess(resend("+970599999888"));
    assertThat(iam.sender.all()).isEmpty();
  }
}
