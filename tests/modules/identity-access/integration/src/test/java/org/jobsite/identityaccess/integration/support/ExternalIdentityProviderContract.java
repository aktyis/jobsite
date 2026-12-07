package org.jobsite.identityaccess.integration.support;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Role;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.identityaccess.domain.model.EmailAddress;
import org.jobsite.identityaccess.domain.model.IssuedTokens;
import org.jobsite.identityaccess.domain.model.LoginIdentity;
import org.jobsite.identityaccess.domain.model.MfaEnrollment;
import org.jobsite.identityaccess.domain.model.MobileNumber;
import org.jobsite.identityaccess.domain.model.RawPassword;
import org.jobsite.identityaccess.domain.model.SessionId;
import org.jobsite.identityaccess.domain.port.ExternalIdentityProvider;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * The {@link ExternalIdentityProvider} port contract (package §5.1; T-BC01-I11), written once and
 * run against every adapter: {@code LocalExternalIdentityProvider} in the default integration run
 * and {@code KeycloakExternalIdentityProvider} against a Testcontainers Keycloak (tag {@code
 * keycloak}, Q-BC01-P07).
 */
public abstract class ExternalIdentityProviderContract {

  /** The adapter under test. */
  protected abstract ExternalIdentityProvider provider();

  /** "Now" as the adapter sees it (for TOTP codes). */
  protected abstract Instant now();

  /**
   * Moves the adapter's time forward one TOTP step (30 s), so confirm and verify use different
   * codes (N-3: no reliance on code reuse); a no-op where the adapter uses wall time.
   */
  protected abstract void nextTotpStep();

  /** Creates whatever the adapter needs before {@code createUser} (e.g. the local account row). */
  protected abstract void prepareAccount(UserAccountId id, String email, String mobile);

  private UserAccountId givenUser(String password) {
    UserAccountId id = new UserAccountId(UUID.randomUUID());
    String email = "contract-" + id.value() + "@example.ps";
    String mobile = IdentityAccessItSupport.newMobile();
    prepareAccount(id, email, mobile);
    LoginIdentity identity =
        new LoginIdentity(EmailAddress.of(email).value(), MobileNumber.of(mobile).value());
    Result<Void> created =
        provider()
            .createUser(
                id, identity, password == null ? null : new RawPassword(password.toCharArray()));
    assertThat(created.isSuccess()).as("createUser -> %s", created).isTrue();
    return id;
  }

  private static RawPassword pw(String text) {
    return new RawPassword(text.toCharArray());
  }

  private static void assertCode(Result<?> result, String code) {
    assertThat(result.isFailure()).as("expected %s but was %s", code, result).isTrue();
    assertThat(result.error().code()).isEqualTo(code);
  }

  @Test
  @DisplayName(
      "T-BC01-I11 createUser then verifyPassword: right password ok, wrong one IDENTITY_ACCESS_INVALID_CREDENTIALS")
  void createAndVerify() {
    UserAccountId id = givenUser("Passw0rd");

    assertThat(provider().verifyPassword(id, pw("Passw0rd")).isSuccess()).isTrue();
    assertCode(
        provider().verifyPassword(id, pw("Wrong0ne")), "IDENTITY_ACCESS_INVALID_CREDENTIALS");
  }

  @Test
  @DisplayName("T-BC01-I11 a user created without password (STAFF) cannot log in until setPassword")
  void staffWithoutPassword() {
    UserAccountId id = givenUser(null);

    assertCode(
        provider().verifyPassword(id, pw("Passw0rd")), "IDENTITY_ACCESS_INVALID_CREDENTIALS");
    assertThat(provider().setPassword(id, pw("Passw0rd")).isSuccess()).isTrue();
    assertThat(provider().verifyPassword(id, pw("Passw0rd")).isSuccess()).isTrue();
  }

  @Test
  @DisplayName("T-BC01-I11 setPassword replaces the password")
  void setPassword() {
    UserAccountId id = givenUser("Passw0rd");

    assertThat(provider().setPassword(id, pw("N3wSecret")).isSuccess()).isTrue();

    assertCode(
        provider().verifyPassword(id, pw("Passw0rd")), "IDENTITY_ACCESS_INVALID_CREDENTIALS");
    assertThat(provider().verifyPassword(id, pw("N3wSecret")).isSuccess()).isTrue();
  }

  @Test
  @DisplayName("T-BC01-I11 disableUser / enableUser / revokeSessions succeed and are idempotent")
  void disableEnable() {
    UserAccountId id = givenUser("Passw0rd");

    assertThat(provider().disableUser(id).isSuccess()).isTrue();
    assertThat(provider().disableUser(id).isSuccess()).isTrue();
    assertThat(provider().revokeSessions(id).isSuccess()).isTrue();
    assertThat(provider().enableUser(id).isSuccess()).isTrue();
    assertThat(provider().enableUser(id).isSuccess()).isTrue();
    assertThat(provider().verifyPassword(id, pw("Passw0rd")).isSuccess()).isTrue();
  }

  @Test
  @DisplayName(
      "T-BC01-I11 deleteUser removes the credentials; deleting an unknown user succeeds (idempotent)")
  void deleteUser() {
    UserAccountId id = givenUser("Passw0rd");

    assertThat(provider().deleteUser(id).isSuccess()).isTrue();

    assertCode(
        provider().verifyPassword(id, pw("Passw0rd")), "IDENTITY_ACCESS_INVALID_CREDENTIALS");
    assertThat(provider().deleteUser(id).isSuccess()).isTrue();
    assertThat(provider().deleteUser(new UserAccountId(UUID.randomUUID())).isSuccess()).isTrue();
  }

  @Test
  @DisplayName(
      "T-BC01-I11 TOTP enrollment: otpauth URI + secret; a wrong code is IDENTITY_ACCESS_MFA_CODE_INVALID; the RFC 6238 code of the secret confirms and then verifies")
  void totpEnrollment() throws Exception {
    UserAccountId id = givenUser("Passw0rd");

    Result<MfaEnrollment> begun = provider().beginTotpEnrollment(id);

    assertThat(begun.isSuccess()).as("begin -> %s", begun).isTrue();
    assertThat(begun.value().otpauthUri()).startsWith("otpauth://totp/");
    String secret = begun.value().secretForManualEntry();
    assertThat(secret).isNotBlank();
    String code = totp(secret, now());
    String wrong = code.equals("000000") ? "111111" : "000000";
    assertCode(provider().confirmTotpEnrollment(id, wrong), "IDENTITY_ACCESS_MFA_CODE_INVALID");
    assertThat(provider().confirmTotpEnrollment(id, code).isSuccess()).isTrue();
    nextTotpStep();
    assertThat(provider().verifyTotp(id, totp(secret, now())).isSuccess()).isTrue();
    assertCode(provider().verifyTotp(id, wrong), "IDENTITY_ACCESS_MFA_CODE_INVALID");
  }

  @Test
  @DisplayName("T-BC01-I11 issueTokens returns an access token, an id token and a future expiry")
  void issueTokens() {
    UserAccountId id = givenUser("Passw0rd");

    Result<IssuedTokens> tokens =
        provider()
            .issueTokens(id, new SessionId(UUID.randomUUID()), Set.of(Role.JOB_SEEKER), false);

    assertThat(tokens.isSuccess()).as("issueTokens -> %s", tokens).isTrue();
    assertThat(tokens.value().accessToken()).isNotBlank();
    assertThat(tokens.value().idToken()).isNotBlank();
    assertThat(tokens.value().expiresAt()).isAfter(now());
  }

  static String totp(String base32Secret, Instant at) throws Exception {
    return Totp.code(base32Secret, at);
  }
}
