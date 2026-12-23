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
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Mutation-kill tests T5 and T6 ({@code build/reviews/BC-01.mutation.md}): token hygiene
 * (INV-BC01-05 newer link supersedes older, INV-BC01-06 resend limits for email links, random
 * secrets) and access-log completeness (INV-BC01-15, §5.2 {@code detailCode} "an error code, never
 * free text", arch N-8).
 */
@Tag("BC-01")
class TokenAndAccessLogMutationTest {

  private static final String EMAIL = "lina@example.ps";
  private static final String MOBILE = "+970599000111";
  private static final Duration RESEND_MIN_INTERVAL = Duration.ofSeconds(60);

  private final IdentityHarness iam = new IdentityHarness();

  private Result<Void> requestLink(UserAccountId id) {
    return iam.bus.send(new RequestEmailVerificationCommand(TestActors.jobSeeker(id)));
  }

  private String lastLinkToken() {
    return RecordingMessageSender.tokenOf(
        iam.sender.last(Kind.EMAIL_VERIFICATION_LINK, EMAIL).link());
  }

  private int linksSent() {
    return iam.sender.ofKindTo(Kind.EMAIL_VERIFICATION_LINK, EMAIL).size();
  }

  // ------------------------------------------------------------------ T5 token hygiene

  @Test
  @DisplayName(
      "T5 INV-BC01-05 a second RequestEmailVerification supersedes the first link: the first gives EMAIL_TOKEN_INVALID, the second works")
  void newerEmailLinkInvalidatesOlder() {
    UserAccountId id = iam.givenActiveSeeker(EMAIL, MOBILE);
    assertSuccess(requestLink(id));
    String first = lastLinkToken();
    iam.clock.advance(RESEND_MIN_INTERVAL.plusSeconds(1));
    assertSuccess(requestLink(id));
    String second = lastLinkToken();

    assertFailure(
        iam.bus.send(new VerifyEmailCommand(first)), "IDENTITY_ACCESS_EMAIL_TOKEN_INVALID");
    assertThat(iam.contactLookup.findContact(id).orElseThrow().emailVerified()).isFalse();
    assertSuccess(iam.bus.send(new VerifyEmailCommand(second)));
    assertThat(iam.contactLookup.findContact(id).orElseThrow().emailVerified()).isTrue();
  }

  @Test
  @DisplayName(
      "T5 INV-BC01-06 a link request sooner than resendMinInterval (60 s) gets OTP_RESEND_RATE_LIMITED and sends no email")
  void emailLinkMinInterval() {
    UserAccountId id = iam.givenActiveSeeker(EMAIL, MOBILE);
    assertSuccess(requestLink(id));

    iam.clock.advance(Duration.ofSeconds(30));
    assertFailure(requestLink(id), "IDENTITY_ACCESS_OTP_RESEND_RATE_LIMITED");

    assertThat(linksSent()).isEqualTo(1);
  }

  @Test
  @DisplayName(
      "T5 INV-BC01-06 link requests beyond maxResendsPerHour (5) get OTP_RESEND_RATE_LIMITED and send no email")
  void emailLinkHourlyLimit() {
    UserAccountId id = iam.givenActiveSeeker(EMAIL, MOBILE);
    for (int i = 0; i < 5; i++) {
      assertSuccess(requestLink(id));
      iam.clock.advance(RESEND_MIN_INTERVAL.plusSeconds(1));
    }

    assertFailure(requestLink(id), "IDENTITY_ACCESS_OTP_RESEND_RATE_LIMITED");

    assertThat(linksSent()).isEqualTo(5);
  }

  @Test
  @DisplayName(
      "T5 two MFA challenge tokens issued for two logins have different secret parts, each at least 32 characters")
  void challengeSecretsAreRandom() {
    UserAccountId id = iam.givenActiveSeeker(EMAIL, MOBILE);
    Actor self = TestActors.jobSeeker(id);
    assertSuccess(iam.bus.send(new EnrollMfaCommand(self, null)));
    assertSuccess(iam.bus.send(new ConfirmMfaEnrollmentCommand(self, VALID_TOTP)));

    String first =
        ((LogInOutcome.MfaRequired) assertSuccess(iam.logIn(EMAIL, PASSWORD))).mfaChallengeToken();
    String second =
        ((LogInOutcome.MfaRequired) assertSuccess(iam.logIn(EMAIL, PASSWORD))).mfaChallengeToken();

    String secret1 = first.substring(first.indexOf('.') + 1);
    String secret2 = second.substring(second.indexOf('.') + 1);
    assertThat(secret1).hasSizeGreaterThanOrEqualTo(32);
    assertThat(secret2).hasSizeGreaterThanOrEqualTo(32);
    assertThat(secret1).isNotEqualTo(secret2);
  }

  // ------------------------------------------------------------------ T6 access log

  @Test
  @DisplayName(
      "T6 INV-BC01-15 §5.2 arch N-8 DisableUserAccount logs an error-code-shaped reason as detailCode; free text is never persisted (detailCode null)")
  void disableReasonCode() {
    UserAccountId coded = iam.givenActiveSeeker(EMAIL, MOBILE);
    UserAccountId freeText = iam.givenActiveSeeker("omar@example.ps", "+970599000222");

    assertSuccess(
        iam.identityAdministration.disableUserAccount(coded, ADMIN_ACCOUNT, "FRAUD_REPORT"));
    assertSuccess(
        iam.identityAdministration.disableUserAccount(
            freeText, ADMIN_ACCOUNT, "spam from a@b.com"));

    assertThat(iam.accessLogOf(coded))
        .filteredOn(e -> e.eventType().equals("ACCOUNT_DISABLED"))
        .singleElement()
        .satisfies(e -> assertThat(e.detailCode()).isEqualTo("FRAUD_REPORT"));
    assertThat(iam.accessLogOf(freeText))
        .filteredOn(e -> e.eventType().equals("ACCOUNT_DISABLED"))
        .singleElement()
        .satisfies(e -> assertThat(e.detailCode()).isNull());
  }

  @Test
  @DisplayName("T6 INV-BC01-15 CompleteFirstLoginMfaEnrollment logs MFA_ENABLED exactly once")
  void firstLoginEnrollmentLogged() {
    UserAccountId staff =
        assertSuccess(
            iam.bus.send(
                new CreateStaffAccountCommand(
                    "editor@jobsite.ps", "+970599100100", Set.of(Role.ADMIN), Language.EN, ADMIN)));
    iam.givenPasswordSetWithSmsCode("editor@jobsite.ps", "+970599100100", PASSWORD);
    String ticket =
        ((LogInOutcome.MfaEnrollmentRequired)
                assertSuccess(iam.logIn("editor@jobsite.ps", PASSWORD)))
            .mfaEnrollmentToken();

    assertSuccess(iam.bus.send(new CompleteFirstLoginMfaEnrollmentCommand(ticket, VALID_TOTP)));

    assertThat(iam.accessLogOf(staff))
        .filteredOn(e -> e.eventType().equals("MFA_ENABLED"))
        .singleElement()
        .satisfies(e -> {
          assertThat(e.userAccountId()).isEqualTo(staff);
          assertThat(e.outcome()).isEqualTo("SUCCESS");
        });
  }

  @Test
  @DisplayName(
      "T6 INV-BC01-15 INV-BC01-19 DeleteUnactivatedAccount logs UNACTIVATED_ACCOUNT_DELETED for the removed account")
  void deleteUnactivatedLogged() {
    UserAccountId pending = iam.givenPendingSeeker(EMAIL, MOBILE);

    assertSuccess(iam.identityProvider.deleteUnactivatedAccount(pending));

    assertThat(iam.accessLogOf(pending))
        .filteredOn(e -> e.eventType().equals("UNACTIVATED_ACCOUNT_DELETED"))
        .singleElement()
        .satisfies(e -> assertThat(e.outcome()).isEqualTo("SUCCESS"));
  }
}
