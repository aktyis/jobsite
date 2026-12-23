package org.jobsite.identityaccess.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.infrastructure.security.ActorAuthentication;
import org.jobsite.buildingblocks.sharedkernel.Role;
import org.jobsite.buildingblocks.testing.TestActors;
import org.jobsite.identityaccess.contracts.events.AccountType;
import org.jobsite.identityaccess.integration.support.ActorProbeController;
import org.jobsite.identityaccess.integration.support.OidcIntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MvcResult;

/**
 * Slice S6 — per-request identity refinement in OIDC mode (IAM {@code AuthenticatedRequestRefiner}
 * behind the kernel resource server): idle timeout and current roles on every request (T-BC01-I10,
 * I12; AC-15, 28, 32; Q-BC01-P01, P03).
 */
class SessionOidcIT extends OidcIntegrationTest {

  private MvcResult getWithBearer(String path, String token) throws Exception {
    var request = get(path);
    if (token != null) {
      request = request.header("Authorization", "Bearer " + token);
    }
    return mvc.perform(request).andReturn();
  }

  private Map<String, Object> probe(String token) throws Exception {
    MvcResult result = getWithBearer(ActorProbeController.PATH, token);
    assertThat(result.getResponse().getStatus())
        .as(result.getResponse().getContentAsString())
        .isEqualTo(200);
    return body(result);
  }

  /** Runs an IdentityProvider call as BC-05 would, inside an employer OWNER's request. */
  private Result<Void> asEmployerOwner(java.util.function.Supplier<Result<Void>> call) {
    var previous = SecurityContextHolder.getContext().getAuthentication();
    SecurityContextHolder.getContext()
        .setAuthentication(
            new ActorAuthentication(
                TestActors.employerOwner(
                    new org.jobsite.buildingblocks.sharedkernel.UserAccountId(UUID.randomUUID()))));
    try {
      return call.get();
    } finally {
      SecurityContextHolder.getContext().setAuthentication(previous);
    }
  }

  @Test
  @DisplayName(
      "T-BC01-I10 AC-BC01-15 OIDC mode: after idleTimeout GET /sessions/current returns 401 IDENTITY_ACCESS_SESSION_EXPIRED, the session is ended with IDLE_TIMEOUT and SESSION_EXPIRED is logged")
  void idleTimeout() throws Exception {
    Login login = givenActiveSeeker();
    String token = accessToken(login.email());
    String sid = (String) claims(token).get("sid");
    assertThat(getWithBearer("/api/v1/sessions/current", token).getResponse().getStatus())
        .isEqualTo(200);

    clock.advance(Duration.ofMinutes(30).plusSeconds(1));
    MvcResult expired = getWithBearer("/api/v1/sessions/current", token);

    assertThat(expired.getResponse().getStatus()).isEqualTo(401);
    assertThat(body(expired).get("code")).isEqualTo("IDENTITY_ACCESS_SESSION_EXPIRED");
    Map<String, Object> session =
        jdbc.sql(
                "SELECT end_reason, ended_at FROM identity_access.user_session WHERE session_id = :s")
            .param("s", UUID.fromString(sid))
            .query()
            .singleRow();
    assertThat(session.get("end_reason")).isEqualTo("IDLE_TIMEOUT");
    assertThat(session.get("ended_at")).isNotNull();
    assertThat(
            count(
                "SELECT count(*) FROM identity_access.access_log_entry WHERE user_account_id = ?"
                    + " AND event_type = 'SESSION_EXPIRED'",
                login.id().value()))
        .isOne();
    // any other module's endpoint is refused the same way (the refiner runs on every request)
    MvcResult probe = getWithBearer(ActorProbeController.PATH, token);
    assertThat(probe.getResponse().getStatus()).isEqualTo(401);
    assertThat(body(probe).get("code")).isEqualTo("IDENTITY_ACCESS_SESSION_EXPIRED");
  }

  @Test
  @DisplayName(
      "AC-BC01-16 INV-BC01-10 OIDC mode: activity moves idleExpiresAt (a request at +20 min keeps the session alive at +40 min)")
  void activityTouchesSession() throws Exception {
    Login login = givenActiveSeeker();
    String token = accessToken(login.email());

    clock.advance(Duration.ofMinutes(20));
    assertThat(getWithBearer(ActorProbeController.PATH, token).getResponse().getStatus())
        .isEqualTo(200);
    clock.advance(Duration.ofMinutes(20));

    assertThat(getWithBearer("/api/v1/sessions/current", token).getResponse().getStatus())
        .isEqualTo(200);
  }

  @Test
  @DisplayName(
      "T-BC01-I12 AC-BC01-28 AC-BC01-32 OIDC mode: a token issued with {EMPLOYER_RECRUITER}; after revokeEmployerRole the next request's CurrentUser.actor() has roles {} without a new login")
  void roleChangeOnNextRequest() throws Exception {
    Login login = givenActiveAccount(AccountType.EMPLOYER, null);
    Result<Void> granted =
        asEmployerOwner(
            () -> identityProvider.grantEmployerRole(login.id(), Role.EMPLOYER_RECRUITER));
    assertThat(granted.isSuccess()).as("grant -> %s", describe(granted)).isTrue();
    String token = accessToken(login.email());
    assertThat(claims(token).get("sub")).isEqualTo(login.id().value().toString());

    Map<String, Object> before = probe(token);
    assertThat(before.get("type")).isEqualTo("USER");
    assertThat(before.get("userAccountId")).isEqualTo(login.id().value().toString());
    assertThat(ActorProbeController.roles(before)).containsExactly("EMPLOYER_RECRUITER");
    assertThat(before.get("mfaVerified")).isEqualTo(false);

    Result<Void> revoked =
        asEmployerOwner(
            () -> identityProvider.revokeEmployerRole(login.id(), Role.EMPLOYER_RECRUITER));
    assertThat(revoked.isSuccess()).as("revoke -> %s", describe(revoked)).isTrue();

    assertThat(ActorProbeController.roles(probe(token))).isEmpty();
  }

  @Test
  @DisplayName(
      "AC-BC01-28 OIDC mode: a role assigned by ADMIN is effective on the user's next request")
  void roleAssignmentOnNextRequest() throws Exception {
    Login login = givenActiveAccount(AccountType.EMPLOYER, null);
    String token = accessToken(login.email());
    assertThat(ActorProbeController.roles(probe(token))).isEmpty();

    Result<Void> granted =
        asEmployerOwner(
            () -> identityProvider.grantEmployerRole(login.id(), Role.EMPLOYER_RECRUITER));
    assertThat(granted.isSuccess()).isTrue();

    assertThat(ActorProbeController.roles(probe(token))).isEqualTo(List.of("EMPLOYER_RECRUITER"));
  }

  @Test
  @DisplayName("AC-BC01-32 OIDC mode: a request without a token sees Actor.guest()")
  void guest() throws Exception {
    Map<String, Object> guest = probe(null);

    assertThat(guest.get("type")).isEqualTo("GUEST");
    assertThat(guest.get("userAccountId")).isNull();
  }

  @Test
  @DisplayName("AC-BC01-32 OIDC mode: an invalid bearer token gets 401 COMMON_UNAUTHENTICATED")
  void invalidToken() throws Exception {
    MvcResult result = getWithBearer(ActorProbeController.PATH, "not.a.jwt");

    assertThat(result.getResponse().getStatus()).isEqualTo(401);
    assertThat(body(result).get("code")).isEqualTo("COMMON_UNAUTHENTICATED");
  }
}
