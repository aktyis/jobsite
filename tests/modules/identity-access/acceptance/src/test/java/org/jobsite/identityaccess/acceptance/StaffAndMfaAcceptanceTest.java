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
import org.jobsite.identityaccess.acceptance.support.FakeExternalIdentityProvider.Issued;
import org.jobsite.identityaccess.acceptance.support.IdentityHarness;
import org.jobsite.identityaccess.acceptance.support.RecordingMessageSender.Kind;
import org.jobsite.identityaccess.application.command.BeginFirstLoginMfaEnrollmentCommand;
import org.jobsite.identityaccess.application.command.CompleteFirstLoginMfaEnrollmentCommand;
import org.jobsite.identityaccess.application.command.ConfirmMfaEnrollmentCommand;
import org.jobsite.identityaccess.application.command.CreateStaffAccountCommand;
import org.jobsite.identityaccess.application.command.EnrollMfaCommand;
import org.jobsite.identityaccess.application.command.EnsureBootstrapAdminCommand;
import org.jobsite.identityaccess.application.command.LogInOutcome;
import org.jobsite.identityaccess.application.command.MfaEnrollmentView;
import org.jobsite.identityaccess.application.command.VerifyMfaCodeCommand;
import org.jobsite.identityaccess.contracts.events.AccountLocked;
import org.jobsite.identityaccess.domain.model.IssuedTokens;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** Slice S4 — staff accounts, bootstrap ADMIN, TOTP MFA (INV-BC01-09; AC-11, 12, 37, 41). */
@Tag("BC-01")
class StaffAndMfaAcceptanceTest {

  private static final String STAFF_EMAIL = "editor@jobsite.ps";
  private static final String STAFF_MOBILE = "+970599100100";

  private final IdentityHarness iam = new IdentityHarness();

  private Result<UserAccountId> createStaff(Set<Role> roles) {
    return iam.bus.send(
        new CreateStaffAccountCommand(STAFF_EMAIL, STAFF_MOBILE, roles, Language.EN, ADMIN));
  }

  /** Staff with password set, first login done up to the enrollment token. */
  private String givenStaffAtFirstLogin(Set<Role> roles) {
    assertSuccess(createStaff(roles));
    iam.givenPasswordSetWithSmsCode(STAFF_EMAIL, STAFF_MOBILE, PASSWORD);
    LogInOutcome outcome = assertSuccess(iam.logIn(STAFF_EMAIL, PASSWORD));
    assertThat(outcome).isInstanceOf(LogInOutcome.MfaEnrollmentRequired.class);
    return ((LogInOutcome.MfaEnrollmentRequired) outcome).mfaEnrollmentToken();
  }

  @Test
  @DisplayName(
      "T-BC01-A33 AC-BC01-37 CreateStaffAccount(CONTENT_EDITOR) by ADMIN: STAFF ACTIVE without password, one set-password SMS, STAFF_ACCOUNT_CREATED logged with the admin as actor")
  void createStaffAccount() {
    UserAccountId id = assertSuccess(createStaff(Set.of(Role.CONTENT_EDITOR)));

    assertThat(iam.sender.all())
        .singleElement()
        .satisfies(s -> {
          assertThat(s.kind()).isEqualTo(Kind.PASSWORD_RESET_SMS);
          assertThat(s.to()).isEqualTo(STAFF_MOBILE);
          assertThat(s.language()).isEqualTo(Language.EN);
        });
    assertThat(iam.idp.hasUser(id)).isTrue();
    assertThat(iam.events.events()).isEmpty();
    // no password yet: any password is refused like a wrong one
    assertFailure(iam.logIn(STAFF_EMAIL, PASSWORD), "IDENTITY_ACCESS_INVALID_CREDENTIALS");
    assertThat(iam.accessLogOf(id))
        .filteredOn(e -> e.eventType().equals("STAFF_ACCOUNT_CREATED"))
        .singleElement()
        .satisfies(e -> assertThat(e.actorId()).isEqualTo(ADMIN_ACCOUNT));
    // ACTIVE (no OTP activation): the SMS code sets the password and login proceeds to MFA
    // enrollment
    iam.givenPasswordSetWithSmsCode(STAFF_EMAIL, STAFF_MOBILE, PASSWORD);
    assertThat(assertSuccess(iam.logIn(STAFF_EMAIL, PASSWORD)))
        .isInstanceOf(LogInOutcome.MfaEnrollmentRequired.class);
  }

  @Test
  @DisplayName(
      "T-BC01-A33 AC-BC01-37 CreateStaffAccount with roles {JOB_SEEKER} returns IDENTITY_ACCESS_ROLE_NOT_ASSIGNABLE; nothing created")
  void staffRoleNotAssignable() {
    assertFailure(createStaff(Set.of(Role.JOB_SEEKER)), "IDENTITY_ACCESS_ROLE_NOT_ASSIGNABLE");
    assertThat(iam.sender.all()).isEmpty();
    assertThat(iam.idp.userCount()).isZero();
  }

  @Test
  @DisplayName(
      "§10 CreateStaffAccount validates like createUserAccount: taken email/mobile, invalid email/mobile")
  void staffValidation() {
    iam.givenActiveSeeker("lina@example.ps", "+970599000111");

    assertFailure(
        iam.bus.send(
            new CreateStaffAccountCommand(
                "lina@example.ps", STAFF_MOBILE, Set.of(Role.ADMIN), Language.EN, ADMIN)),
        "IDENTITY_ACCESS_EMAIL_TAKEN");
    assertFailure(
        iam.bus.send(
            new CreateStaffAccountCommand(
                STAFF_EMAIL, "+970599000111", Set.of(Role.ADMIN), Language.EN, ADMIN)),
        "IDENTITY_ACCESS_MOBILE_TAKEN");
    assertFailure(
        iam.bus.send(
            new CreateStaffAccountCommand(
                "bad", STAFF_MOBILE, Set.of(Role.ADMIN), Language.EN, ADMIN)),
        "IDENTITY_ACCESS_INVALID_EMAIL");
    assertFailure(
        iam.bus.send(
            new CreateStaffAccountCommand(
                STAFF_EMAIL, "0599100100", Set.of(Role.ADMIN), Language.EN, ADMIN)),
        "IDENTITY_ACCESS_INVALID_MOBILE");
  }

  @Test
  @DisplayName(
      "T-BC01-A14 AC-BC01-12 AC-BC01-37 a STAFF ADMIN without MFA gets only an enrollment token; Begin → otpauth URI; Complete with a valid code → tokens with mfaVerified=true; the token cannot be reused")
  void firstLoginEnrollment() {
    String token = givenStaffAtFirstLogin(Set.of(Role.ADMIN));
    assertThat(iam.idp.issued()).isEmpty();

    MfaEnrollmentView view =
        assertSuccess(iam.bus.send(new BeginFirstLoginMfaEnrollmentCommand(token)));
    assertThat(view.otpauthUri()).startsWith("otpauth://totp/");
    assertThat(view.secretForManualEntry()).isNotBlank();

    IssuedTokens tokens =
        assertSuccess(iam.bus.send(new CompleteFirstLoginMfaEnrollmentCommand(token, VALID_TOTP)));
    assertThat(tokens.accessToken()).isNotBlank();
    Issued issued = iam.idp.lastIssued();
    assertThat(issued.mfaVerified()).isTrue();
    assertThat(issued.roles()).containsExactly(Role.ADMIN);

    assertFailure(
        iam.bus.send(new CompleteFirstLoginMfaEnrollmentCommand(token, VALID_TOTP)),
        "IDENTITY_ACCESS_MFA_ENROLLMENT_TOKEN_INVALID");
    assertFailure(
        iam.bus.send(new BeginFirstLoginMfaEnrollmentCommand(token)),
        "IDENTITY_ACCESS_MFA_ENROLLMENT_TOKEN_INVALID");
    assertThat(iam.idp.issued()).hasSize(1);
  }

  @Test
  @DisplayName(
      "AC-BC01-12 the enrollment token is refused with a wrong TOTP code (MFA_CODE_INVALID), after 10 min, and when unknown (MFA_ENROLLMENT_TOKEN_INVALID)")
  void enrollmentTokenRules() {
    String token = givenStaffAtFirstLogin(Set.of(Role.VERIFICATION_OFFICER));
    assertSuccess(iam.bus.send(new BeginFirstLoginMfaEnrollmentCommand(token)));

    assertFailure(
        iam.bus.send(new CompleteFirstLoginMfaEnrollmentCommand(token, "000000")),
        "IDENTITY_ACCESS_MFA_CODE_INVALID");
    assertFailure(
        iam.bus.send(new BeginFirstLoginMfaEnrollmentCommand("not-a-token")),
        "IDENTITY_ACCESS_MFA_ENROLLMENT_TOKEN_INVALID");
    iam.clock.advance(Duration.ofMinutes(10).plusSeconds(1));
    assertFailure(
        iam.bus.send(new CompleteFirstLoginMfaEnrollmentCommand(token, VALID_TOTP)),
        "IDENTITY_ACCESS_MFA_ENROLLMENT_TOKEN_INVALID");
    assertThat(iam.idp.issued()).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC01-A15 AC-BC01-11 AC-BC01-12 an ADMIN with MFA enrolled gets MfaRequired(challengeToken) on the correct password; VerifyMfaCode with a valid code → tokens with mfaVerified=true")
  void mfaRequiredForEnrolledAdmin() {
    String enrollment = givenStaffAtFirstLogin(Set.of(Role.ADMIN));
    assertSuccess(iam.bus.send(new CompleteFirstLoginMfaEnrollmentCommand(enrollment, VALID_TOTP)));
    int issuedBefore = iam.idp.issued().size();

    LogInOutcome outcome = assertSuccess(iam.logIn(STAFF_EMAIL, PASSWORD));

    assertThat(outcome).isInstanceOf(LogInOutcome.MfaRequired.class);
    assertThat(iam.idp.issued()).hasSize(issuedBefore);
    String challenge = ((LogInOutcome.MfaRequired) outcome).mfaChallengeToken();
    assertFailure(
        iam.bus.send(new VerifyMfaCodeCommand(challenge, "000000")),
        "IDENTITY_ACCESS_MFA_CODE_INVALID");
    IssuedTokens tokens =
        assertSuccess(iam.bus.send(new VerifyMfaCodeCommand(challenge, VALID_TOTP)));
    assertThat(tokens.accessToken()).isNotBlank();
    assertThat(iam.idp.lastIssued().mfaVerified()).isTrue();
    assertThat(iam.idp.issued()).hasSize(issuedBefore + 1);
  }

  @Test
  @DisplayName(
      "§10 VerifyMfaCode failures count as failed logins: 5 wrong codes lock the account and publish AccountLocked once; MFA_FAILED is logged")
  void wrongMfaCodesLock() {
    String enrollment = givenStaffAtFirstLogin(Set.of(Role.ADMIN));
    assertSuccess(iam.bus.send(new CompleteFirstLoginMfaEnrollmentCommand(enrollment, VALID_TOTP)));
    UserAccountId id = iam.idp.lastIssued().userAccountId();
    String challenge =
        ((LogInOutcome.MfaRequired) assertSuccess(iam.logIn(STAFF_EMAIL, PASSWORD)))
            .mfaChallengeToken();

    for (int i = 0; i < 5; i++) {
      Result<IssuedTokens> r = iam.bus.send(new VerifyMfaCodeCommand(challenge, "00000" + i));
      assertThat(r.isFailure()).isTrue();
    }

    assertThat(iam.events.eventsOfType(AccountLocked.class))
        .singleElement()
        .satisfies(e -> assertThat(e.userAccountId()).isEqualTo(id));
    assertFailure(iam.logIn(STAFF_EMAIL, PASSWORD), "IDENTITY_ACCESS_ACCOUNT_LOCKED");
    assertThat(iam.accessEventTypesOf(id)).contains("MFA_FAILED");
  }

  @Test
  @DisplayName(
      "AC-BC01-11 a non-administrative user can enroll TOTP; afterwards every login requires a valid TOTP code before tokens are issued; MFA_ENABLED logged")
  void voluntaryEnrollment() {
    UserAccountId id = iam.givenActiveSeeker("lina@example.ps", "+970599000111");
    Actor self = TestActors.jobSeeker(id);

    MfaEnrollmentView view = assertSuccess(iam.bus.send(new EnrollMfaCommand(self, null)));
    assertThat(view.otpauthUri()).startsWith("otpauth://totp/");
    assertFailure(
        iam.bus.send(new ConfirmMfaEnrollmentCommand(self, "000000")),
        "IDENTITY_ACCESS_MFA_CODE_INVALID");
    assertThat(assertSuccess(iam.logIn("lina@example.ps", PASSWORD)))
        .isInstanceOf(LogInOutcome.Authenticated.class);
    assertSuccess(iam.bus.send(new ConfirmMfaEnrollmentCommand(self, VALID_TOTP)));
    int issuedBefore = iam.idp.issued().size();

    LogInOutcome outcome = assertSuccess(iam.logIn("lina@example.ps", PASSWORD));

    assertThat(outcome).isInstanceOf(LogInOutcome.MfaRequired.class);
    assertThat(iam.idp.issued()).hasSize(issuedBefore);
    assertSuccess(
        iam.bus.send(
            new VerifyMfaCodeCommand(
                ((LogInOutcome.MfaRequired) outcome).mfaChallengeToken(), VALID_TOTP)));
    assertThat(iam.idp.lastIssued().mfaVerified()).isTrue();
    assertThat(iam.accessEventTypesOf(id)).contains("MFA_ENABLED");
  }

  @Test
  @DisplayName(
      "T-BC01-A38 AC-BC01-41 EnsureBootstrapAdmin with no ADMIN creates one STAFF ADMIN and sends a set-password SMS; a second run is a no-op")
  void bootstrapAdmin() {
    EnsureBootstrapAdminCommand command =
        new EnsureBootstrapAdminCommand("root@jobsite.ps", "+970599200200", Language.EN);

    assertSuccess(iam.bus.send(command));

    assertThat(iam.sender.ofKindTo(Kind.PASSWORD_RESET_SMS, "+970599200200")).hasSize(1);
    assertThat(iam.idp.userCount()).isEqualTo(1);
    iam.givenPasswordSetWithSmsCode("root@jobsite.ps", "+970599200200", PASSWORD);
    assertThat(assertSuccess(iam.logIn("root@jobsite.ps", PASSWORD)))
        .isInstanceOf(LogInOutcome.MfaEnrollmentRequired.class);

    assertSuccess(iam.bus.send(command));

    assertThat(iam.sender.ofKind(Kind.PASSWORD_RESET_SMS)).hasSize(1);
    assertThat(iam.idp.userCount()).isEqualTo(1);
  }

  @Test
  @DisplayName("AC-BC01-41 EnsureBootstrapAdmin does nothing when an account already holds ADMIN")
  void bootstrapAdminNotNeeded() {
    assertSuccess(createStaff(Set.of(Role.ADMIN)));
    iam.sender.clear();

    assertSuccess(
        iam.bus.send(
            new EnsureBootstrapAdminCommand("root@jobsite.ps", "+970599200200", Language.EN)));

    assertThat(iam.sender.all()).isEmpty();
    assertThat(iam.idp.userCount()).isEqualTo(1);
  }
}
