package org.jobsite.identityaccess.integration;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.jobsite.buildingblocks.testing.TestActors;
import org.jobsite.identityaccess.integration.support.IdentityAccessIntegrationTest;
import org.jobsite.identityaccess.integration.support.Totp;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MvcResult;

/**
 * Slice S4 — the first-login enrollment confirmation and MFA verification endpoints over REST with
 * the {@code LocalExternalIdentityProvider} (package §12; AC-11, 12, 32, 37). The test acts as the
 * authenticator app: it computes the RFC 6238 code from {@code secretForManualEntry} at the
 * adapter's clock.
 */
class MfaEndpointsIT extends IdentityAccessIntegrationTest {

  private static final String ADMIN_HEADER =
      TestActors.ADMIN_ACCOUNT.value() + ";roles=ADMIN;mfa=true";

  private void assertProblem(MvcResult result, int status, String code) throws Exception {
    assertThat(result.getResponse().getStatus())
        .as("status of %s", result.getResponse().getContentAsString())
        .isEqualTo(status);
    assertThat(result.getResponse().getContentType()).startsWith("application/problem+json");
    assertThat(body(result).get("code")).isEqualTo(code);
  }

  private static List<String> amr(Map<String, Object> claims) {
    Object amr = claims.get("amr");
    return amr instanceof List<?> list ? list.stream().map(String::valueOf).toList() : List.of();
  }

  @Test
  @DisplayName(
      "AC-BC01-12 AC-BC01-37 AC-BC01-32 §12 staff ADMIN: POST /sessions/mfa-enrollments/confirmations with a wrong code → 400 MFA_CODE_INVALID, bad token → 401 MFA_ENROLLMENT_TOKEN_INVALID, valid TOTP → 201 with tokens whose amr contains mfa")
  void firstLoginConfirmation() throws Exception {
    String email = newEmail();
    String mobile = newMobile();
    MvcResult created =
        postJson(
            "/api/v1/admin/staff-accounts",
            Map.of(
                "email",
                email,
                "mobile",
                mobile,
                "roles",
                List.of("ADMIN"),
                "preferredLanguage",
                "en"),
            ADMIN_HEADER);
    assertThat(created.getResponse().getStatus()).isEqualTo(201);
    String resetCode = sender.to(mobile).get(0).code();
    assertThat(
            postJson(
                    "/api/v1/password-resets",
                    Map.of("loginName", email, "code", resetCode, "newPassword", PASSWORD),
                    null)
                .getResponse()
                .getStatus())
        .isEqualTo(204);
    String token = (String) body(logIn(email, PASSWORD)).get("mfaEnrollmentToken");
    MvcResult enrollment =
        postJson("/api/v1/sessions/mfa-enrollments", Map.of("mfaEnrollmentToken", token), null);
    assertThat(enrollment.getResponse().getStatus()).isEqualTo(201);
    String secret = (String) body(enrollment).get("secretForManualEntry");
    String code = Totp.code(secret, clock.instant());
    String wrong = code.equals("000000") ? "111111" : "000000";

    assertProblem(
        postJson(
            "/api/v1/sessions/mfa-enrollments/confirmations",
            Map.of("mfaEnrollmentToken", token, "code", wrong),
            null),
        400,
        "IDENTITY_ACCESS_MFA_CODE_INVALID");
    assertProblem(
        postJson(
            "/api/v1/sessions/mfa-enrollments/confirmations",
            Map.of("mfaEnrollmentToken", "bogus", "code", code),
            null),
        401,
        "IDENTITY_ACCESS_MFA_ENROLLMENT_TOKEN_INVALID");
    MvcResult confirmed =
        postJson(
            "/api/v1/sessions/mfa-enrollments/confirmations",
            Map.of("mfaEnrollmentToken", token, "code", code),
            null);

    assertThat(confirmed.getResponse().getStatus())
        .as(confirmed.getResponse().getContentAsString())
        .isEqualTo(201);
    Map<String, Object> claims = claims((String) body(confirmed).get("accessToken"));
    assertThat(amr(claims)).contains("mfa");
    assertThat(claims.get("sub")).isEqualTo(body(created).get("userAccountId"));

    // AC-BC01-11: later logins need a TOTP code before tokens are issued
    clock.advance(Duration.ofSeconds(30));
    MvcResult second = logIn(email, PASSWORD);
    assertThat(second.getResponse().getStatus()).isEqualTo(201);
    Map<String, Object> secondBody = body(second);
    assertThat(secondBody.get("mfaRequired")).isEqualTo(true);
    assertThat(secondBody.get("accessToken")).isNull();
    String challenge = (String) secondBody.get("mfaChallengeToken");
    String next = Totp.code(secret, clock.instant());
    String nextWrong = next.equals("000000") ? "111111" : "000000";

    assertProblem(
        postJson(
            "/api/v1/sessions/mfa-verifications",
            Map.of("mfaChallengeToken", challenge, "code", nextWrong),
            null),
        401,
        "IDENTITY_ACCESS_MFA_CODE_INVALID");
    MvcResult verified =
        postJson(
            "/api/v1/sessions/mfa-verifications",
            Map.of("mfaChallengeToken", challenge, "code", next),
            null);

    assertThat(verified.getResponse().getStatus())
        .as(verified.getResponse().getContentAsString())
        .isEqualTo(201);
    assertThat(amr(claims((String) body(verified).get("accessToken")))).contains("mfa");
  }

  @Test
  @DisplayName(
      "§12 POST /sessions/mfa-verifications: after 5 wrong codes the account is locked → 423 IDENTITY_ACCESS_ACCOUNT_LOCKED")
  void mfaVerificationLocks() throws Exception {
    String email = newEmail();
    String mobile = newMobile();
    postJson(
        "/api/v1/admin/staff-accounts",
        Map.of(
            "email",
            email,
            "mobile",
            mobile,
            "roles",
            List.of("CONTENT_EDITOR"),
            "preferredLanguage",
            "en"),
        ADMIN_HEADER);
    postJson(
        "/api/v1/password-resets",
        Map.of(
            "loginName", email, "code", sender.to(mobile).get(0).code(), "newPassword", PASSWORD),
        null);
    String token = (String) body(logIn(email, PASSWORD)).get("mfaEnrollmentToken");
    String secret =
        (String)
            body(postJson(
                    "/api/v1/sessions/mfa-enrollments", Map.of("mfaEnrollmentToken", token), null))
                .get("secretForManualEntry");
    assertThat(
            postJson(
                    "/api/v1/sessions/mfa-enrollments/confirmations",
                    Map.of("mfaEnrollmentToken", token, "code", Totp.code(secret, clock.instant())),
                    null)
                .getResponse()
                .getStatus())
        .isEqualTo(201);
    clock.advance(Duration.ofSeconds(30));
    String challenge = (String) body(logIn(email, PASSWORD)).get("mfaChallengeToken");
    String good = Totp.code(secret, clock.instant());
    String bad = good.equals("000000") ? "111111" : "000000";

    for (int i = 0; i < 5; i++) {
      postJson(
          "/api/v1/sessions/mfa-verifications",
          Map.of("mfaChallengeToken", challenge, "code", bad),
          null);
    }

    assertProblem(logIn(email, PASSWORD), 423, "IDENTITY_ACCESS_ACCOUNT_LOCKED");
  }
}
