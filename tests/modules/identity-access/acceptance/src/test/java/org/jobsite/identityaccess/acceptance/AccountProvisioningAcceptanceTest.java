package org.jobsite.identityaccess.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.identityaccess.acceptance.support.ResultAssertions.assertFailure;
import static org.jobsite.identityaccess.acceptance.support.ResultAssertions.assertSuccess;

import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.Role;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.identityaccess.acceptance.support.IdentityHarness;
import org.jobsite.identityaccess.acceptance.support.RecordingMessageSender.Kind;
import org.jobsite.identityaccess.acceptance.support.RecordingMessageSender.Sent;
import org.jobsite.identityaccess.contracts.api.ContactDetails;
import org.jobsite.identityaccess.contracts.api.CreateUserAccountRequest;
import org.jobsite.identityaccess.contracts.events.AccountType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Slice S1 — {@code createUserAccount} and the {@code deleteUnactivatedAccount} compensation
 * (INV-BC01-01, 02, 03, 19; AC-01, 02, 03, 34, 38, 42).
 */
@Tag("BC-01")
class AccountProvisioningAcceptanceTest {

  private static final String EMAIL = "lina@example.ps";
  private static final String MOBILE = "+970599000111";

  private final IdentityHarness iam = new IdentityHarness();

  @Test
  @DisplayName(
      "T-BC01-A01 AC-BC01-01 AC-BC01-42 createUserAccount(SEEKER, JOB_SEEKER) creates a PENDING_ACTIVATION account, IdP user and exactly one activation SMS; no email, no event")
  void createSeeker() {
    UserAccountId id = assertSuccess(iam.createSeeker(EMAIL, MOBILE));

    assertThat(iam.idp.hasUser(id)).isTrue();
    assertThat(iam.idp.identityOf(id).email().value()).isEqualTo(EMAIL);
    assertThat(iam.idp.identityOf(id).mobile().value()).isEqualTo(MOBILE);
    assertThat(iam.sender.all())
        .containsExactly(
            new Sent(Kind.ACTIVATION_SMS, MOBILE, IdentityHarness.CODE, null, Language.AR));
    assertThat(iam.events.events()).isEmpty();
    // PENDING_ACTIVATION: cannot log in yet, mobile not verified
    assertFailure(
        iam.logIn(EMAIL, IdentityHarness.PASSWORD), "IDENTITY_ACCESS_ACCOUNT_NOT_ACTIVATED");
    ContactDetails contact = iam.contactLookup.findContact(id).orElseThrow();
    assertThat(contact).isEqualTo(new ContactDetails(id, EMAIL, false, MOBILE, false, Language.AR));
  }

  @Test
  @DisplayName("T-BC01-A01 AC-BC01-01 the activation SMS uses the account's language (EN)")
  void activationSmsInAccountLanguage() {
    assertSuccess(
        iam.identityProvider.createUserAccount(
            new CreateUserAccountRequest(
                AccountType.EMPLOYER,
                Role.EMPLOYER_OWNER,
                "owner@example.ps",
                "+972569000222",
                IdentityHarness.PASSWORD.toCharArray(),
                Language.EN)));

    assertThat(iam.sender.ofKind(Kind.ACTIVATION_SMS))
        .singleElement()
        .satisfies(s -> {
          assertThat(s.to()).isEqualTo("+972569000222");
          assertThat(s.language()).isEqualTo(Language.EN);
        });
  }

  @Test
  @DisplayName("T-BC01-A01 AC-BC01-01 the email is stored lower-cased (EmailAddress normalization)")
  void emailNormalized() {
    UserAccountId id = assertSuccess(iam.createSeeker("Lina.Haddad@Example.PS", MOBILE));

    assertThat(iam.contactLookup.findContact(id).orElseThrow().email())
        .isEqualTo("lina.haddad@example.ps");
  }

  @Test
  @DisplayName(
      "T-BC01-A02 AC-BC01-02 an email already used returns IDENTITY_ACCESS_EMAIL_TAKEN; IdP not called, no SMS, nothing created")
  void emailTaken() {
    iam.givenPendingSeeker(EMAIL, MOBILE);
    iam.sender.clear();
    int accounts = iam.accounts.count();

    Result<UserAccountId> second = iam.createSeeker(EMAIL, "+970599000112");

    assertFailure(second, "IDENTITY_ACCESS_EMAIL_TAKEN");
    assertThat(iam.idp.createUserCalls()).isEqualTo(1);
    assertThat(iam.sender.all()).isEmpty();
    assertThat(iam.accounts.count()).isEqualTo(accounts);
  }

  @Test
  @DisplayName(
      "T-BC01-A03 AC-BC01-02 a mobile already used returns IDENTITY_ACCESS_MOBILE_TAKEN; nothing created")
  void mobileTaken() {
    iam.givenActiveSeeker(EMAIL, MOBILE);
    iam.sender.clear();
    int accounts = iam.accounts.count();

    Result<UserAccountId> second = iam.createSeeker("other@example.ps", MOBILE);

    assertFailure(second, "IDENTITY_ACCESS_MOBILE_TAKEN");
    assertThat(iam.idp.createUserCalls()).isEqualTo(1);
    assertThat(iam.sender.all()).isEmpty();
    assertThat(iam.accounts.count()).isEqualTo(accounts);
  }

  @Test
  @DisplayName(
      "T-BC01-A04 AC-BC01-03 a weak password returns IDENTITY_ACCESS_PASSWORD_POLICY_VIOLATION listing every failed rule (MIN_LENGTH, UPPER, DIGIT), nothing created")
  void weakPassword() {
    Result<UserAccountId> result =
        iam.identityProvider.createUserAccount(
            new CreateUserAccountRequest(
                AccountType.SEEKER,
                Role.JOB_SEEKER,
                EMAIL,
                MOBILE,
                "abc".toCharArray(),
                Language.AR));

    assertFailure(result, "IDENTITY_ACCESS_PASSWORD_POLICY_VIOLATION");
    assertThat(result.error().message()).contains("MIN_LENGTH", "UPPER", "DIGIT");
    assertThat(result.error().message()).doesNotContain("LOWER", "SYMBOL");
    assertThat(result.error().message()).doesNotContain("abc");
    assertThat(iam.idp.createUserCalls()).isZero();
    assertThat(iam.sender.all()).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC01-A34 AC-BC01-38 mobile \"0599123456\" returns IDENTITY_ACCESS_INVALID_MOBILE; nothing created")
  void invalidMobile() {
    Result<UserAccountId> result = iam.createSeeker(EMAIL, "0599123456");

    assertFailure(result, "IDENTITY_ACCESS_INVALID_MOBILE");
    assertThat(iam.idp.createUserCalls()).isZero();
    assertThat(iam.accounts.count()).isZero();
    assertThat(iam.sender.all()).isEmpty();
  }

  @Test
  @DisplayName(
      "AC-BC01-38 every mobile outside ^\\+97[02]5[69]\\d{7}$ is rejected; +970 59x and +972 56x are accepted")
  void mobileFormat() {
    for (String bad :
        new String[] {
          "+970499123456", "+97059912345", "+9705991234567", "+971599123456", "+970579123456"
        }) {
      assertFailure(
          iam.createSeeker("x" + bad.hashCode() + "@example.ps", bad),
          "IDENTITY_ACCESS_INVALID_MOBILE");
    }
    assertSuccess(iam.createSeeker("a@example.ps", "+970599123456"));
    assertSuccess(iam.createSeeker("b@example.ps", "+972569123456"));
  }

  @Test
  @DisplayName("§9.3 an invalid email returns IDENTITY_ACCESS_INVALID_EMAIL; nothing created")
  void invalidEmail() {
    assertFailure(iam.createSeeker("not-an-email", MOBILE), "IDENTITY_ACCESS_INVALID_EMAIL");
    assertFailure(iam.createSeeker("a@b@example.ps", MOBILE), "IDENTITY_ACCESS_INVALID_EMAIL");
    assertThat(iam.idp.createUserCalls()).isZero();
  }

  @Test
  @DisplayName(
      "INV-BC01-12 §9.3 createUserAccount(SEEKER, ADMIN) returns IDENTITY_ACCESS_ROLE_NOT_ASSIGNABLE")
  void seekerCannotBeAdmin() {
    Result<UserAccountId> result =
        iam.identityProvider.createUserAccount(
            new CreateUserAccountRequest(
                AccountType.SEEKER,
                Role.ADMIN,
                EMAIL,
                MOBILE,
                IdentityHarness.PASSWORD.toCharArray(),
                Language.AR));

    assertFailure(result, "IDENTITY_ACCESS_ROLE_NOT_ASSIGNABLE");
    assertThat(iam.idp.createUserCalls()).isZero();
  }

  @Test
  @DisplayName(
      "§9.3 IdP unavailable during createUserAccount returns IDENTITY_ACCESS_PROVIDER_UNAVAILABLE; no SMS")
  void providerUnavailable() {
    iam.idp.setUnavailable(true);

    assertFailure(iam.createSeeker(EMAIL, MOBILE), "IDENTITY_ACCESS_PROVIDER_UNAVAILABLE");
    assertThat(iam.sender.all()).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC01-A30 AC-BC01-34 deleteUnactivatedAccount removes a PENDING_ACTIVATION account (row, OTPs, IdP user); repeating it succeeds")
  void deleteUnactivated() {
    UserAccountId u = iam.givenPendingSeeker(EMAIL, MOBILE);

    assertSuccess(iam.identityProvider.deleteUnactivatedAccount(u));

    assertThat(iam.accounts.findById(u)).isEmpty();
    assertThat(iam.otpChallenges.of(u)).isEmpty();
    assertThat(iam.idp.deleted()).containsExactly(u);
    assertThat(iam.contactLookup.findContact(u)).isEmpty();
    // the email and mobile are free again
    assertSuccess(iam.createSeeker(EMAIL, MOBILE));
    // second call: idempotent compensation
    assertSuccess(iam.identityProvider.deleteUnactivatedAccount(u));
  }

  @Test
  @DisplayName(
      "T-BC01-A30 AC-BC01-34 deleteUnactivatedAccount on an ACTIVE account returns IDENTITY_ACCESS_INVALID_TRANSITION and deletes nothing")
  void deleteActivatedRefused() {
    UserAccountId v = iam.givenActiveSeeker(EMAIL, MOBILE);

    assertFailure(
        iam.identityProvider.deleteUnactivatedAccount(v), "IDENTITY_ACCESS_INVALID_TRANSITION");

    assertThat(iam.accounts.findById(v)).isPresent();
    assertThat(iam.idp.hasUser(v)).isTrue();
    assertThat(iam.idp.deleted()).isEmpty();
    assertThat(iam.contactLookup.findContact(v)).isPresent();
  }

  @Test
  @DisplayName("T-BC01-A30 AC-BC01-34 deleteUnactivatedAccount for an unknown id succeeds")
  void deleteUnknown() {
    assertSuccess(iam.identityProvider.deleteUnactivatedAccount(IdentityHarness.unknownAccount()));
  }

  @Test
  @DisplayName(
      "§9.3 deleteUnactivatedAccount with the IdP unavailable returns IDENTITY_ACCESS_PROVIDER_UNAVAILABLE")
  void deleteProviderUnavailable() {
    UserAccountId u = iam.givenPendingSeeker(EMAIL, MOBILE);
    iam.idp.setUnavailable(true);

    assertFailure(
        iam.identityProvider.deleteUnactivatedAccount(u), "IDENTITY_ACCESS_PROVIDER_UNAVAILABLE");
  }
}
