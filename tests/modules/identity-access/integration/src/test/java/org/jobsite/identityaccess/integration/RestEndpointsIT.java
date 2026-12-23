package org.jobsite.identityaccess.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.jobsite.buildingblocks.sharedkernel.Role;
import org.jobsite.buildingblocks.testing.TestActors;
import org.jobsite.identityaccess.contracts.events.AccountType;
import org.jobsite.identityaccess.integration.support.IdentityAccessIntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * REST endpoints of package §12 with the real security chain (stub mode): success statuses, the §12
 * error statuses and problem+json {@code code} (Foundations §10.5 controller tests; T-BC01-I09;
 * AC-07, 09, 14, 16, 17 HTTP parts).
 */
class RestEndpointsIT extends IdentityAccessIntegrationTest {

  private static final String ADMIN_HEADER =
      TestActors.ADMIN_ACCOUNT.value() + ";roles=ADMIN;mfa=true";
  private static final String ADMIN_NO_MFA_HEADER =
      TestActors.ADMIN_ACCOUNT.value() + ";roles=ADMIN;mfa=false";

  private MvcResult perform(MockHttpServletRequestBuilder request, String stubHeader, Object body)
      throws Exception {
    if (stubHeader != null) {
      request = request.header(STUB_HEADER, stubHeader);
    }
    if (body != null) {
      request =
          request.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
    }
    return mvc.perform(request).andReturn();
  }

  private void assertProblem(MvcResult result, int status, String code) throws Exception {
    assertThat(result.getResponse().getStatus())
        .as("status of %s", result.getResponse().getContentAsString())
        .isEqualTo(status);
    assertThat(result.getResponse().getContentType()).startsWith("application/problem+json");
    assertThat(body(result).get("code")).isEqualTo(code);
  }

  private static int status(MvcResult result) {
    return result.getResponse().getStatus();
  }

  private String seekerHeader(Login login, String sid) {
    return login.id().value() + ";roles=JOB_SEEKER" + (sid == null ? "" : ";sid=" + sid);
  }

  // ---------------------------------------------------------------- sessions

  @Test
  @DisplayName(
      "T-BC01-I09 AC-BC01-09 POST /sessions with the LocalExternalIdentityProvider: 201, JWT with iss, sub, aud, exp, iat, sid; sub = userAccountId; by email and by mobile; no mfa in amr")
  void loginIssuesOidcTokens() throws Exception {
    Login login = givenActiveSeeker();

    MvcResult byEmail = logIn(login.email(), PASSWORD);
    MvcResult byMobile = logIn(login.mobile(), PASSWORD);

    assertThat(status(byEmail)).isEqualTo(201);
    assertThat(status(byMobile)).isEqualTo(201);
    Map<String, Object> response = body(byEmail);
    assertThat(response.get("mfaRequired")).isEqualTo(false);
    assertThat(response.get("mfaEnrollmentRequired")).isEqualTo(false);
    assertThat((String) response.get("idToken")).isNotBlank();
    assertThat(response.get("expiresAt")).isNotNull();
    for (MvcResult r : List.of(byEmail, byMobile)) {
      Map<String, Object> claims = claims((String) body(r).get("accessToken"));
      assertThat(claims).containsKeys("iss", "sub", "aud", "exp", "iat", "sid");
      assertThat(claims.get("sub")).isEqualTo(login.id().value().toString());
      Object amr = claims.get("amr");
      if (amr instanceof List<?> list) {
        assertThat(list.contains("mfa")).as("amr %s", list).isFalse();
      }
    }
    assertThat(claims((String) body(byEmail).get("accessToken")).get("sid"))
        .isNotEqualTo(claims((String) body(byMobile).get("accessToken")).get("sid"));
  }

  @Test
  @DisplayName(
      "§12 AC-BC01-20 POST /sessions errors: 401 INVALID_CREDENTIALS (unknown login has the identical body), 403 ACCOUNT_NOT_ACTIVATED, 423 ACCOUNT_LOCKED, 403 ACCOUNT_DISABLED")
  void loginErrors() throws Exception {
    Login active = givenActiveSeeker();
    Login pending = givenPendingAccount(AccountType.SEEKER, Role.JOB_SEEKER);

    MvcResult wrong = logIn(active.email(), "Wrong0ne");
    MvcResult unknown = logIn(newEmail(), "Wrong0ne");
    assertProblem(wrong, 401, "IDENTITY_ACCESS_INVALID_CREDENTIALS");
    assertProblem(unknown, 401, "IDENTITY_ACCESS_INVALID_CREDENTIALS");
    Map<String, Object> wrongBody = body(wrong);
    Map<String, Object> unknownBody = body(unknown);
    assertThat(unknownBody.get("detail")).isEqualTo(wrongBody.get("detail"));
    assertThat(unknownBody.get("title")).isEqualTo(wrongBody.get("title"));

    assertProblem(logIn(pending.email(), PASSWORD), 403, "IDENTITY_ACCESS_ACCOUNT_NOT_ACTIVATED");

    for (int i = 0; i < 4; i++) {
      logIn(active.email(), "Wrong0ne");
    }
    assertProblem(logIn(active.email(), PASSWORD), 423, "IDENTITY_ACCESS_ACCOUNT_LOCKED");

    Login disabled = givenActiveSeeker();
    assertSuccess(
        identityAdministration.disableUserAccount(
            disabled.id(), TestActors.ADMIN_ACCOUNT, "BANNED"));
    assertProblem(logIn(disabled.email(), PASSWORD), 403, "IDENTITY_ACCESS_ACCOUNT_DISABLED");
  }

  @Test
  @DisplayName(
      "AC-BC01-16 Q-BC01-P09 GET /sessions/current (200 with idleExpiresAt and warnAt), POST /sessions/current/extensions (200), DELETE /sessions/current (204); afterwards 401 IDENTITY_ACCESS_SESSION_EXPIRED; without a session reference 401 COMMON_UNAUTHENTICATED")
  void currentSessionLifecycle() throws Exception {
    Login login = givenActiveSeeker();
    String sid = (String) claims(accessToken(login.email())).get("sid");
    String header = seekerHeader(login, sid);

    MvcResult current = perform(get("/api/v1/sessions/current"), header, null);
    assertThat(status(current)).isEqualTo(200);
    Map<String, Object> session = body(current);
    assertThat(session.get("userAccountId")).isEqualTo(login.id().value().toString());
    assertThat(session.get("roles")).isEqualTo(List.of("JOB_SEEKER"));
    assertThat(session).containsKeys("idleExpiresAt", "warnAt");

    clock.advance(Duration.ofMinutes(5));
    MvcResult extended = perform(post("/api/v1/sessions/current/extensions"), header, null);
    assertThat(status(extended)).isEqualTo(200);
    assertThat(java.time.Instant.parse((String) body(extended).get("idleExpiresAt")))
        .isAfter(java.time.Instant.parse((String) session.get("idleExpiresAt")));

    assertThat(status(perform(delete("/api/v1/sessions/current"), header, null))).isEqualTo(204);
    assertProblem(
        perform(get("/api/v1/sessions/current"), header, null),
        401,
        "IDENTITY_ACCESS_SESSION_EXPIRED");
    assertProblem(
        perform(post("/api/v1/sessions/current/extensions"), header, null),
        401,
        "IDENTITY_ACCESS_SESSION_EXPIRED");
    assertProblem(
        perform(delete("/api/v1/sessions/current"), seekerHeader(login, null), null),
        401,
        "COMMON_UNAUTHENTICATED");
    assertProblem(
        perform(get("/api/v1/sessions/current"), null, null), 401, "COMMON_UNAUTHENTICATED");
  }

  @Test
  @DisplayName(
      "AC-BC01-37 §12 a STAFF ADMIN logs in over REST: 201 with mfaEnrollmentRequired and a token, no access token; POST /sessions/mfa-enrollments returns the otpauth URI; a bad token gets 401 MFA_ENROLLMENT_TOKEN_INVALID")
  void staffFirstLoginOverRest() throws Exception {
    String email = newEmail();
    String mobile = newMobile();
    MvcResult created =
        perform(
            post("/api/v1/admin/staff-accounts"),
            ADMIN_HEADER,
            Map.of(
                "email",
                email,
                "mobile",
                mobile,
                "roles",
                List.of("ADMIN"),
                "preferredLanguage",
                "en"));
    assertThat(status(created)).as(created.getResponse().getContentAsString()).isEqualTo(201);
    assertThat(body(created)).containsKey("userAccountId");
    String code = sender.to(mobile).get(0).code();
    assertThat(
            status(
                perform(
                    post("/api/v1/password-resets"),
                    null,
                    Map.of("loginName", email, "code", code, "newPassword", PASSWORD))))
        .isEqualTo(204);

    MvcResult login = logIn(email, PASSWORD);

    assertThat(status(login)).isEqualTo(201);
    Map<String, Object> response = body(login);
    assertThat(response.get("mfaEnrollmentRequired")).isEqualTo(true);
    assertThat(response.get("accessToken")).isNull();
    String token = (String) response.get("mfaEnrollmentToken");
    MvcResult enrollment =
        perform(
            post("/api/v1/sessions/mfa-enrollments"), null, Map.of("mfaEnrollmentToken", token));
    assertThat(status(enrollment)).isEqualTo(201);
    assertThat((String) body(enrollment).get("otpauthUri")).startsWith("otpauth://totp/");
    assertProblem(
        perform(
            post("/api/v1/sessions/mfa-enrollments"), null, Map.of("mfaEnrollmentToken", "bogus")),
        401,
        "IDENTITY_ACCESS_MFA_ENROLLMENT_TOKEN_INVALID");
  }

  // ---------------------------------------------------------------- activation

  @Test
  @DisplayName(
      "§14.1 AC-BC01-05 AC-BC01-06 POST /account-activations: 400 OTP_INVALID for a wrong code, 410 OTP_EXPIRED after expiry, 204 with a fresh code")
  void activationEndpoint() throws Exception {
    Login pending = givenPendingAccount(AccountType.SEEKER, Role.JOB_SEEKER);

    assertProblem(
        perform(
            post("/api/v1/account-activations"),
            null,
            Map.of("mobile", pending.mobile(), "code", "000000")),
        400,
        "IDENTITY_ACCESS_OTP_INVALID");
    clock.advance(Duration.ofMinutes(6));
    assertProblem(
        perform(
            post("/api/v1/account-activations"),
            null,
            Map.of("mobile", pending.mobile(), "code", CODE)),
        410,
        "IDENTITY_ACCESS_OTP_EXPIRED");
    assertThat(
            status(
                perform(
                    post("/api/v1/account-activations/resends"),
                    null,
                    Map.of("mobile", pending.mobile()))))
        .isEqualTo(202);
    assertThat(
            status(
                perform(
                    post("/api/v1/account-activations"),
                    null,
                    Map.of("mobile", pending.mobile(), "code", CODE))))
        .isEqualTo(204);
    assertThat(status(pending.id())).isEqualTo("ACTIVE");
  }

  @Test
  @DisplayName(
      "AC-BC01-05 POST /account-activations: 429 OTP_ATTEMPTS_EXCEEDED on the 5th wrong code")
  void activationAttemptsExceeded() throws Exception {
    Login pending = givenPendingAccount(AccountType.SEEKER, Role.JOB_SEEKER);
    for (int i = 0; i < 4; i++) {
      perform(
          post("/api/v1/account-activations"),
          null,
          Map.of("mobile", pending.mobile(), "code", "00000" + i));
    }

    assertProblem(
        perform(
            post("/api/v1/account-activations"),
            null,
            Map.of("mobile", pending.mobile(), "code", "000009")),
        429,
        "IDENTITY_ACCESS_OTP_ATTEMPTS_EXCEEDED");
  }

  @Test
  @DisplayName(
      "AC-BC01-07 POST /account-activations/resends within 60 s returns 429 OTP_RESEND_RATE_LIMITED")
  void resendRateLimited() throws Exception {
    Login pending = givenPendingAccount(AccountType.SEEKER, Role.JOB_SEEKER);

    assertProblem(
        perform(
            post("/api/v1/account-activations/resends"), null, Map.of("mobile", pending.mobile())),
        429,
        "IDENTITY_ACCESS_OTP_RESEND_RATE_LIMITED");
  }

  // ---------------------------------------------------------------- credentials

  @Test
  @DisplayName(
      "AC-BC01-17 POST /password-reset-requests always returns 202 with the same body for known and unknown login names")
  void resetRequestUniform() throws Exception {
    Login login = givenActiveSeeker();

    MvcResult known =
        perform(post("/api/v1/password-reset-requests"), null, Map.of("loginName", login.email()));
    MvcResult unknown =
        perform(post("/api/v1/password-reset-requests"), null, Map.of("loginName", newEmail()));

    assertThat(status(known)).isEqualTo(202);
    assertThat(status(unknown)).isEqualTo(202);
    assertThat(unknown.getResponse().getContentAsString())
        .isEqualTo(known.getResponse().getContentAsString());
  }

  @Test
  @DisplayName(
      "§12 POST /password-resets: 400 RESET_CODE_INVALID for a wrong code, 422 PASSWORD_POLICY_VIOLATION for a weak password, 204 on success")
  void passwordResetEndpoint() throws Exception {
    Login login = givenActiveSeeker();
    perform(post("/api/v1/password-reset-requests"), null, Map.of("loginName", login.mobile()));

    assertProblem(
        perform(
            post("/api/v1/password-resets"),
            null,
            Map.of("loginName", login.mobile(), "code", "000000", "newPassword", "N3wSecret")),
        400,
        "IDENTITY_ACCESS_RESET_CODE_INVALID");
    assertProblem(
        perform(
            post("/api/v1/password-resets"),
            null,
            Map.of("loginName", login.mobile(), "code", CODE, "newPassword", "weak")),
        422,
        "IDENTITY_ACCESS_PASSWORD_POLICY_VIOLATION");
    assertThat(
            status(
                perform(
                    post("/api/v1/password-resets"),
                    null,
                    Map.of("loginName", login.mobile(), "code", CODE, "newPassword", "N3wSecret"))))
        .isEqualTo(204);
    assertThat(status(logIn(login.email(), "N3wSecret"))).isEqualTo(201);
  }

  @Test
  @DisplayName(
      "§12 PUT /users/me/password: 401 INVALID_CREDENTIALS for a wrong current password, 422 for a weak new one, 204 on success, 401 COMMON_UNAUTHENTICATED without credentials")
  void changePasswordEndpoint() throws Exception {
    Login login = givenActiveSeeker();
    String header = seekerHeader(login, null);

    assertProblem(
        perform(
            put("/api/v1/users/me/password"),
            header,
            Map.of("currentPassword", "Wrong0ne", "newPassword", "N3wSecret")),
        401,
        "IDENTITY_ACCESS_INVALID_CREDENTIALS");
    assertProblem(
        perform(
            put("/api/v1/users/me/password"),
            header,
            Map.of("currentPassword", PASSWORD, "newPassword", "weak")),
        422,
        "IDENTITY_ACCESS_PASSWORD_POLICY_VIOLATION");
    assertProblem(
        perform(
            put("/api/v1/users/me/password"),
            null,
            Map.of("currentPassword", PASSWORD, "newPassword", "N3wSecret")),
        401,
        "COMMON_UNAUTHENTICATED");
    assertThat(
            status(
                perform(
                    put("/api/v1/users/me/password"),
                    header,
                    Map.of("currentPassword", PASSWORD, "newPassword", "N3wSecret"))))
        .isEqualTo(204);
  }

  @Test
  @DisplayName("AC-BC01-14 GET /password-policy (GUEST) returns 200 with the current rules")
  void passwordPolicyEndpoint() throws Exception {
    MvcResult result = perform(get("/api/v1/password-policy"), null, null);

    assertThat(status(result)).isEqualTo(200);
    Map<String, Object> policy = body(result);
    assertThat(policy)
        .containsEntry("requireUpper", true)
        .containsEntry("requireLower", true)
        .containsEntry("requireDigit", true)
        .containsEntry("requireSymbol", false);
    assertThat(((Number) policy.get("minLength")).intValue()).isEqualTo(8);
  }

  @Test
  @DisplayName(
      "AC-BC01-10 POST /email-verifications/requests (authenticated, 202) and POST /email-verifications (204, then 400 EMAIL_TOKEN_INVALID)")
  void emailVerificationEndpoints() throws Exception {
    Login login = givenActiveSeeker();

    assertThat(
            status(
                perform(
                    post("/api/v1/email-verifications/requests"), seekerHeader(login, null), null)))
        .isEqualTo(202);
    java.net.URI link = sender.to(login.email()).get(0).link();
    String token = tokenOf(link);
    assertThat(status(perform(post("/api/v1/email-verifications"), null, Map.of("token", token))))
        .isEqualTo(204);
    assertThat(contactLookup.findContact(login.id()).orElseThrow().emailVerified()).isTrue();
    assertProblem(
        perform(post("/api/v1/email-verifications"), null, Map.of("token", token)),
        400,
        "IDENTITY_ACCESS_EMAIL_TOKEN_INVALID");
    assertProblem(
        perform(post("/api/v1/email-verifications/requests"), null, null),
        401,
        "COMMON_UNAUTHENTICATED");
  }

  private static String tokenOf(java.net.URI link) {
    String query = link.getRawQuery();
    if (query != null) {
      for (String pair : query.split("&")) {
        if (pair.startsWith("token=")) {
          return java.net.URLDecoder.decode(
              pair.substring(6), java.nio.charset.StandardCharsets.UTF_8);
        }
      }
    }
    return link.getPath().substring(link.getPath().lastIndexOf('/') + 1);
  }

  @Test
  @DisplayName(
      "AC-BC01-11 POST /users/me/mfa-enrollments returns 201 with an otpauth URI; a wrong confirmation code gets 400 MFA_CODE_INVALID")
  void selfMfaEnrollmentEndpoints() throws Exception {
    Login login = givenActiveSeeker();
    String header = seekerHeader(login, null);

    MvcResult enrollment = perform(post("/api/v1/users/me/mfa-enrollments"), header, null);
    assertThat(status(enrollment)).isEqualTo(201);
    assertThat((String) body(enrollment).get("otpauthUri")).startsWith("otpauth://totp/");
    assertThat((String) body(enrollment).get("secretForManualEntry")).isNotBlank();
    assertProblem(
        perform(
            post("/api/v1/users/me/mfa-enrollments/confirmations"),
            header,
            Map.of("code", "000000")),
        400,
        "IDENTITY_ACCESS_MFA_CODE_INVALID");
  }

  // ---------------------------------------------------------------- admin

  @Test
  @DisplayName(
      "AC-BC01-37 §12 POST /admin/staff-accounts: 400 INVALID_EMAIL / INVALID_MOBILE, 409 EMAIL_TAKEN / MOBILE_TAKEN, 422 ROLE_NOT_ASSIGNABLE; 403 COMMON_FORBIDDEN for a seeker, 403 COMMON_MFA_REQUIRED for ADMIN without MFA, 401 for a guest")
  void staffAccountErrors() throws Exception {
    Login seeker = givenActiveSeeker();
    String path = "/api/v1/admin/staff-accounts";

    assertProblem(
        perform(post(path), ADMIN_HEADER, staff("bad", newMobile(), "ADMIN")),
        400,
        "IDENTITY_ACCESS_INVALID_EMAIL");
    assertProblem(
        perform(post(path), ADMIN_HEADER, staff(newEmail(), "0599", "ADMIN")),
        400,
        "IDENTITY_ACCESS_INVALID_MOBILE");
    assertProblem(
        perform(post(path), ADMIN_HEADER, staff(seeker.email(), newMobile(), "ADMIN")),
        409,
        "IDENTITY_ACCESS_EMAIL_TAKEN");
    assertProblem(
        perform(post(path), ADMIN_HEADER, staff(newEmail(), seeker.mobile(), "ADMIN")),
        409,
        "IDENTITY_ACCESS_MOBILE_TAKEN");
    assertProblem(
        perform(post(path), ADMIN_HEADER, staff(newEmail(), newMobile(), "JOB_SEEKER")),
        422,
        "IDENTITY_ACCESS_ROLE_NOT_ASSIGNABLE");
    assertProblem(
        perform(post(path), seekerHeader(seeker, null), staff(newEmail(), newMobile(), "ADMIN")),
        403,
        "COMMON_FORBIDDEN");
    assertProblem(
        perform(post(path), ADMIN_NO_MFA_HEADER, staff(newEmail(), newMobile(), "ADMIN")),
        403,
        "COMMON_MFA_REQUIRED");
    assertProblem(
        perform(post(path), null, staff(newEmail(), newMobile(), "ADMIN")),
        401,
        "COMMON_UNAUTHENTICATED");
  }

  private static Map<String, Object> staff(String email, String mobile, String role) {
    return Map.of(
        "email", email, "mobile", mobile, "roles", List.of(role), "preferredLanguage", "en");
  }

  @Test
  @DisplayName(
      "AC-BC01-27 §12 GET /admin/roles (200, the fixed role set); PUT/DELETE /admin/user-accounts/{id}/roles/{role}: 204, 404 ACCOUNT_NOT_FOUND, 422 ROLE_NOT_ASSIGNABLE; 403 for a seeker")
  void adminRoleEndpoints() throws Exception {
    Login seeker = givenActiveSeeker();
    MvcResult created =
        perform(
            post("/api/v1/admin/staff-accounts"),
            ADMIN_HEADER,
            staff(newEmail(), newMobile(), "CONTENT_EDITOR"));
    assertThat(status(created)).isEqualTo(201);
    String staffId = (String) body(created).get("userAccountId");

    MvcResult roles = perform(get("/api/v1/admin/roles"), ADMIN_HEADER, null);
    assertThat(status(roles)).isEqualTo(200);
    assertThat(roles.getResponse().getContentAsString())
        .contains("VERIFICATION_OFFICER", "EMPLOYER_RECRUITER");

    assertThat(
            status(
                perform(
                    put("/api/v1/admin/user-accounts/" + staffId + "/roles/VERIFICATION_OFFICER"),
                    ADMIN_HEADER,
                    null)))
        .isEqualTo(204);
    assertThat(
            count(
                "SELECT count(*) FROM identity_access.role_assignment WHERE user_account_id = ?::uuid AND role = 'VERIFICATION_OFFICER'",
                staffId))
        .isOne();
    assertThat(
            status(
                perform(
                    delete(
                        "/api/v1/admin/user-accounts/" + staffId + "/roles/VERIFICATION_OFFICER"),
                    ADMIN_HEADER,
                    null)))
        .isEqualTo(204);
    assertThat(
            count(
                "SELECT count(*) FROM identity_access.role_assignment WHERE user_account_id = ?::uuid AND role = 'VERIFICATION_OFFICER'",
                staffId))
        .isZero();
    assertProblem(
        perform(
            put(
                "/api/v1/admin/user-accounts/"
                    + java.util.UUID.randomUUID()
                    + "/roles/CONTENT_EDITOR"),
            ADMIN_HEADER,
            null),
        404,
        "IDENTITY_ACCESS_ACCOUNT_NOT_FOUND");
    assertProblem(
        perform(
            put("/api/v1/admin/user-accounts/" + seeker.id().value() + "/roles/ADMIN"),
            ADMIN_HEADER,
            null),
        422,
        "IDENTITY_ACCESS_ROLE_NOT_ASSIGNABLE");
    assertProblem(
        perform(get("/api/v1/admin/roles"), seekerHeader(seeker, null), null),
        403,
        "COMMON_FORBIDDEN");
  }
}
