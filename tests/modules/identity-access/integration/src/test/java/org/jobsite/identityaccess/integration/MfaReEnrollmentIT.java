package org.jobsite.identityaccess.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Set;
import org.jobsite.identityaccess.integration.support.IdentityAccessIntegrationTest;
import org.jobsite.identityaccess.integration.support.OutageSwitchExternalIdentityProvider;
import org.jobsite.identityaccess.integration.support.Totp;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * T-BC01-I14 (G-W1-BC01-REENROLL, P3-BC01-MUT-T2b; AC-BC01-43, AC-BC01-44): self-service TOTP
 * re-enrollment over REST needs the current code, and an IdP outage on {@code POST /sessions} and
 * {@code POST /sessions/mfa-verifications} answers 503 without counting toward the lockout. The
 * real {@code LocalExternalIdentityProvider} computes and replay-checks the codes; the outage is
 * simulated by the test-only {@link OutageSwitchExternalIdentityProvider}.
 */
class MfaReEnrollmentIT extends IdentityAccessIntegrationTest {

  private static final String ENROLLMENTS = "/api/v1/users/me/mfa-enrollments";

  @Autowired OutageSwitchExternalIdentityProvider idp;

  @AfterEach
  void idpBackUp() {
    idp.up();
  }

  private MvcResult perform(MockHttpServletRequestBuilder request, String stubHeader, Object body)
      throws Exception {
    request = request.header(STUB_HEADER, stubHeader);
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

  private static String header(Login login) {
    return login.id().value() + ";roles=JOB_SEEKER";
  }

  /** A code that matches none of the steps the adapter tolerates around {@code at}. */
  private static String wrongCode(String secret, Instant at) throws Exception {
    Set<String> near =
        Set.of(
            Totp.code(secret, at.minusSeconds(30)),
            Totp.code(secret, at),
            Totp.code(secret, at.plusSeconds(30)));
    for (String candidate : new String[] {"000000", "111111", "222222", "333333"}) {
      if (!near.contains(candidate)) {
        return candidate;
      }
    }
    throw new IllegalStateException("no wrong code found");
  }

  /** Enrolls and confirms TOTP for {@code login} over REST; returns the confirmed secret. */
  private String givenMfaEnabled(Login login) throws Exception {
    MvcResult enrollment = perform(post(ENROLLMENTS), header(login), null);
    assertThat(enrollment.getResponse().getStatus())
        .as("seed: first enrollment -> %s", enrollment.getResponse().getContentAsString())
        .isEqualTo(201);
    String secret = (String) body(enrollment).get("secretForManualEntry");
    MvcResult confirmed =
        perform(
            post(ENROLLMENTS + "/confirmations"),
            header(login),
            Map.of("code", Totp.code(secret, clock.instant())));
    assertThat(confirmed.getResponse().getStatus())
        .as("seed: confirm -> %s", confirmed.getResponse().getContentAsString())
        .isEqualTo(204);
    clock.advance(Duration.ofSeconds(30));
    return secret;
  }

  @Test
  @DisplayName(
      "T-BC01-I14 AC-BC01-43 POST /users/me/mfa-enrollments with MFA enabled: no body and a wrong currentCode → 400 IDENTITY_ACCESS_MFA_CODE_INVALID; the valid current code → 201 MfaEnrollmentResponse; the same code again (replay) → 400; a wrong code writes MFA_FAILED")
  void reEnrollmentNeedsCurrentCode() throws Exception {
    Login login = givenActiveSeeker();
    String secret = givenMfaEnabled(login);
    String valid = Totp.code(secret, clock.instant());
    String wrong = wrongCode(secret, clock.instant());

    assertProblem(
        perform(post(ENROLLMENTS), header(login), null), 400, "IDENTITY_ACCESS_MFA_CODE_INVALID");
    assertProblem(
        perform(post(ENROLLMENTS), header(login), Map.of("currentCode", wrong)),
        400,
        "IDENTITY_ACCESS_MFA_CODE_INVALID");
    MvcResult started = perform(post(ENROLLMENTS), header(login), Map.of("currentCode", valid));

    assertThat(started.getResponse().getStatus())
        .as(started.getResponse().getContentAsString())
        .isEqualTo(201);
    assertThat((String) body(started).get("otpauthUri")).startsWith("otpauth://totp/");
    assertThat((String) body(started).get("secretForManualEntry")).isNotBlank();
    assertProblem(
        perform(post(ENROLLMENTS), header(login), Map.of("currentCode", valid)),
        400,
        "IDENTITY_ACCESS_MFA_CODE_INVALID");
    assertThat(
            count(
                "SELECT count(*) FROM identity_access.access_log_entry WHERE user_account_id = ?"
                    + " AND event_type = 'MFA_FAILED'",
                login.id().value()))
        .as("wrong code and replay each log MFA_FAILED; the missing code does not")
        .isEqualTo(2);
    // the confirmed factor is unchanged: a later login still needs (and accepts) the old secret
    clock.advance(Duration.ofSeconds(30));
    MvcResult loggedIn = logIn(login.email(), PASSWORD);
    assertThat(body(loggedIn).get("mfaRequired")).isEqualTo(true);
    MvcResult verified =
        postJson(
            "/api/v1/sessions/mfa-verifications",
            Map.of(
                "mfaChallengeToken",
                body(loggedIn).get("mfaChallengeToken"),
                "code",
                Totp.code(secret, clock.instant())),
            null);
    assertThat(verified.getResponse().getStatus())
        .as(verified.getResponse().getContentAsString())
        .isEqualTo(201);
  }

  @Test
  @DisplayName(
      "T-BC01-I14 AC-BC01-44 INV-BC01-07 with the IdP down POST /sessions and POST /sessions/mfa-verifications answer 503 IDENTITY_ACCESS_PROVIDER_UNAVAILABLE; no LOGIN_FAILED or MFA_FAILED row, the account stays ACTIVE and four wrong passwords later still do not lock it")
  void providerOutageIs503AndNotCounted() throws Exception {
    Login login = givenActiveSeeker();
    String secret = givenMfaEnabled(login);
    String challenge = (String) body(logIn(login.email(), PASSWORD)).get("mfaChallengeToken");
    assertThat(challenge).isNotBlank();
    String valid = Totp.code(secret, clock.instant());

    idp.down();
    try {
      for (int i = 0; i < 5; i++) {
        assertProblem(logIn(login.email(), PASSWORD), 503, "IDENTITY_ACCESS_PROVIDER_UNAVAILABLE");
        assertProblem(
            postJson(
                "/api/v1/sessions/mfa-verifications",
                Map.of("mfaChallengeToken", challenge, "code", valid),
                null),
            503,
            "IDENTITY_ACCESS_PROVIDER_UNAVAILABLE");
      }
    } finally {
      idp.up();
    }

    assertThat(
            count(
                "SELECT count(*) FROM identity_access.access_log_entry WHERE user_account_id = ?"
                    + " AND event_type IN ('LOGIN_FAILED', 'MFA_FAILED', 'ACCOUNT_LOCKED')",
                login.id().value()))
        .isZero();
    assertThat(status(login.id())).isEqualTo("ACTIVE");
    for (int i = 0; i < 4; i++) {
      assertProblem(logIn(login.email(), "Wrong0ne"), 401, "IDENTITY_ACCESS_INVALID_CREDENTIALS");
    }
    MvcResult afterwards = logIn(login.email(), PASSWORD);
    assertThat(afterwards.getResponse().getStatus())
        .as(afterwards.getResponse().getContentAsString())
        .isEqualTo(201);
    assertThat(body(afterwards).get("mfaRequired")).isEqualTo(true);
  }
}
