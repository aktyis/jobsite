package org.jobsite.backoffice.integration;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jobsite.backoffice.integration.support.BackOfficeIntegrationTest;
import org.jobsite.backoffice.integration.support.ScriptedOwners;
import org.jobsite.buildingblocks.sharedkernel.AdminId;
import org.jobsite.jobposting.contracts.api.JobPostingReader;
import org.jobsite.jobposting.contracts.api.JobPostingView;
import org.jobsite.matching.contracts.api.MatchingPolicyAdminApi;
import org.jobsite.matching.contracts.api.MatchingPolicyView;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/**
 * T-BC14-I06 (AC-BC14-23, AC-BC14-26, NFR-22, INV-BC14-08) over EVERY {@code /api/v1/admin/**}
 * endpoint of package section 12: no authentication is 401; an administrative role the endpoint
 * does not allow (CONTENT_EDITOR, and for ADMIN-only endpoints also the officer and the policy
 * owner) with MFA is 403 COMMON_FORBIDDEN; an allowed role without MFA is 403 COMMON_MFA_REQUIRED
 * (kernel AdminMfaFilter); an allowed role with MFA gets the success status of the endpoint. Owner
 * fakes answer success; the queue rows needed for the queue endpoints are seeded by SQL. The
 * kernel's own admin endpoints (BC-01, BC-04, BC-06) are not in this host.
 */
class AdminRestSecurityIT extends BackOfficeIntegrationTest {

  private static final String BASE = "/api/v1/admin";

  private record Endpoint(
      HttpMethod method, String path, String json, List<String> roles, int success) {

    @Override
    public String toString() {
      return method + " " + path;
    }
  }

  private static final List<String> OFFICER_OR_ADMIN = List.of("VERIFICATION_OFFICER", "ADMIN");
  private static final List<String> POLICY_OR_ADMIN = List.of("MATCHING_POLICY_OWNER", "ADMIN");
  private static final List<String> ADMIN_ONLY = List.of("ADMIN");

  private static List<Endpoint> endpoints(
      UUID employer, UUID seeker, UUID user, UUID job, UUID partner, UUID document) {
    String reason = "{\"reason\":\"because\"}";
    String from = "from=2026-11-01T00:00:00Z&to=2026-12-01T00:00:00Z";
    List<Endpoint> list = new ArrayList<>();
    // verification queue
    list.add(new Endpoint(HttpMethod.GET, "/verification-queue", null, OFFICER_OR_ADMIN, 200));
    list.add(
        new Endpoint(
            HttpMethod.GET, "/verification-queue/" + employer, null, OFFICER_OR_ADMIN, 200));
    list.add(
        new Endpoint(
            HttpMethod.GET,
            "/verification-queue/" + employer + "/documents/" + document + "/url",
            null,
            OFFICER_OR_ADMIN,
            200));
    list.add(
        new Endpoint(
            HttpMethod.POST,
            "/verification-queue/" + employer + "/approval",
            null,
            OFFICER_OR_ADMIN,
            200));
    list.add(
        new Endpoint(
            HttpMethod.POST,
            "/verification-queue/" + employer + "/rejection",
            reason,
            OFFICER_OR_ADMIN,
            200));
    list.add(
        new Endpoint(
            HttpMethod.POST,
            "/verification-queue/" + employer + "/contact",
            "{\"note\":\"phoned\"}",
            OFFICER_OR_ADMIN,
            200));
    list.add(
        new Endpoint(
            HttpMethod.POST,
            "/verification-queue/" + employer + "/return-to-review",
            null,
            OFFICER_OR_ADMIN,
            200));
    list.add(
        new Endpoint(
            HttpMethod.POST,
            "/employers/" + employer + "/verification-revocation",
            reason,
            OFFICER_OR_ADMIN,
            200));
    // accounts
    list.add(new Endpoint(HttpMethod.GET, "/job-seekers?status=ACTIVE", null, ADMIN_ONLY, 200));
    list.add(
        new Endpoint(
            HttpMethod.POST, "/job-seekers/" + seeker + "/deactivation", reason, ADMIN_ONLY, 200));
    list.add(
        new Endpoint(
            HttpMethod.POST, "/job-seekers/" + seeker + "/reactivation", null, ADMIN_ONLY, 200));
    list.add(new Endpoint(HttpMethod.GET, "/employers", null, ADMIN_ONLY, 200));
    list.add(
        new Endpoint(
            HttpMethod.POST, "/employers/" + employer + "/deactivation", reason, ADMIN_ONLY, 200));
    list.add(
        new Endpoint(HttpMethod.POST, "/employers/" + employer + "/ban", reason, ADMIN_ONLY, 200));
    list.add(
        new Endpoint(
            HttpMethod.POST, "/employers/" + employer + "/reinstatement", null, ADMIN_ONLY, 200));
    list.add(
        new Endpoint(
            HttpMethod.POST, "/user-accounts/" + user + "/password-reset", null, ADMIN_ONLY, 200));
    list.add(
        new Endpoint(HttpMethod.POST, "/user-accounts/" + user + "/unlock", null, ADMIN_ONLY, 200));
    list.add(
        new Endpoint(
            HttpMethod.GET,
            "/user-accounts/" + user + "/access-history?limit=10",
            null,
            ADMIN_ONLY,
            200));
    // audit, settings, follow-ups
    list.add(new Endpoint(HttpMethod.GET, "/audit-entries", null, ADMIN_ONLY, 200));
    list.add(new Endpoint(HttpMethod.GET, "/system-settings", null, ADMIN_ONLY, 200));
    list.add(
        new Endpoint(
            HttpMethod.GET,
            "/system-settings/identity-access.session-timeout-minutes",
            null,
            ADMIN_ONLY,
            200));
    list.add(
        new Endpoint(
            HttpMethod.PUT,
            "/system-settings/identity-access.session-timeout-minutes",
            "{\"value\":\"31\"}",
            ADMIN_ONLY,
            200));
    list.add(new Endpoint(HttpMethod.GET, "/follow-ups", null, ADMIN_ONLY, 200));
    // moderation
    list.add(new Endpoint(HttpMethod.GET, "/job-postings?status=ACTIVE", null, ADMIN_ONLY, 200));
    list.add(
        new Endpoint(
            HttpMethod.GET, "/job-postings/" + job + "/moderation-history", null, ADMIN_ONLY, 200));
    list.add(
        new Endpoint(
            HttpMethod.POST,
            "/moderation-cases",
            "{\"jobPostingId\":\""
                + job
                + "\",\"decision\":\"REINSTATE\",\"reason\":\"appeal accepted\"}",
            ADMIN_ONLY,
            201));
    // policy, taxonomy, partners
    list.add(new Endpoint(HttpMethod.GET, "/matching-policy", null, POLICY_OR_ADMIN, 200));
    list.add(
        new Endpoint(
            HttpMethod.PUT,
            "/matching-policy",
            "{\"threshold\":60,\"weights\":{\"SKILLS\":0.30,\"EDUCATION\":0.20,\"TRAINING\":0.10,\"LOCATION\":0.10,\"EXPERIENCE\":0.20,\"SALARY\":0.10},\"reason\":\"season\"}",
            POLICY_OR_ADMIN,
            200));
    list.add(
        new Endpoint(
            HttpMethod.POST,
            "/matching-policy/rollback",
            "{\"toVersion\":5,\"reason\":\"revert\"}",
            POLICY_OR_ADMIN,
            200));
    list.add(new Endpoint(HttpMethod.POST, "/taxonomy-releases", null, ADMIN_ONLY, 200));
    list.add(new Endpoint(HttpMethod.GET, "/partners", null, ADMIN_ONLY, 200));
    list.add(
        new Endpoint(HttpMethod.POST, "/partners/" + partner + "/approval", null, ADMIN_ONLY, 200));
    list.add(
        new Endpoint(
            HttpMethod.POST,
            "/partners/" + partner + "/recommendation",
            "{\"recommended\":true}",
            ADMIN_ONLY,
            200));
    list.add(
        new Endpoint(
            HttpMethod.POST, "/partners/" + partner + "/suspension", reason, ADMIN_ONLY, 200));
    list.add(
        new Endpoint(
            HttpMethod.POST, "/partners/" + partner + "/reinstatement", null, ADMIN_ONLY, 200));
    // reports and compliance
    list.add(new Endpoint(HttpMethod.GET, "/reports/REGISTRATIONS?" + from, null, ADMIN_ONLY, 200));
    list.add(
        new Endpoint(HttpMethod.GET, "/compliance/purge-runs?limit=10", null, ADMIN_ONLY, 200));
    return list;
  }

  private MockHttpServletRequestBuilder request(Endpoint e) {
    return MockMvcRequestBuilders.request(e.method(), BASE + e.path())
        .contentType(MediaType.APPLICATION_JSON)
        .accept(MediaType.APPLICATION_JSON)
        .content(e.json() == null ? "" : e.json());
  }

  private MockHttpServletResponse send(Endpoint e, String stubHeader) throws Exception {
    MockHttpServletRequestBuilder builder = request(e);
    if (stubHeader != null) {
      builder = builder.header(STUB_HEADER, stubHeader);
    }
    return mvc.perform(builder).andReturn().getResponse();
  }

  /**
   * (Re)seeds the PENDING queue row: an accepted rejection removes it, a contact marks it
   * CONTACTED.
   */
  private void seedQueue(UUID employer) {
    jdbc.sql(
            "INSERT INTO back_office.verification_queue_entry (employer_id, reason, state, enqueued_at)"
                + " VALUES (?, 'seeded', 'PENDING', ?) ON CONFLICT (employer_id) DO UPDATE SET state ="
                + " 'PENDING', last_officer_id = NULL, last_action_at = NULL")
        .param(1, employer)
        .param(2, Timestamp.from(clock.instant().minusSeconds(3600)))
        .update();
  }

  private List<Endpoint> prepared(UUID employer, UUID job, UUID document) {
    seedQueue(employer);
    MatchingPolicyView policy =
        new MatchingPolicyView(
            3,
            "ACTIVE",
            Map.of(
                "SKILLS",
                new BigDecimal("0.30"),
                "EDUCATION",
                new BigDecimal("0.20"),
                "TRAINING",
                new BigDecimal("0.10"),
                "LOCATION",
                new BigDecimal("0.10"),
                "EXPERIENCE",
                new BigDecimal("0.20"),
                "SALARY",
                new BigDecimal("0.10")),
            60,
            20,
            new AdminId(UUID.randomUUID()),
            clock.instant(),
            "initial",
            null);
    owners.on(MatchingPolicyAdminApi.class, "activePolicy", a -> policy);
    owners.on(MatchingPolicyAdminApi.class, "history", a -> List.of(policy));
    owners.on(
        JobPostingReader.class,
        "findById",
        a -> Optional.of(ScriptedOwners.defaultOf(JobPostingView.class, 0)));
    owners.on(
        org.jobsite.jobposting.contracts.api.JobPostingModerationApi.class,
        "reinstate",
        a -> org.jobsite.buildingblocks.domain.Result.success());
    return endpoints(
        employer, UUID.randomUUID(), UUID.randomUUID(), job, UUID.randomUUID(), document);
  }

  @Test
  @DisplayName(
      "T-BC14-I06 AC-BC14-26 NFR-22 every administrative endpoint without authentication is 401 (kernel entry point); no owner is called and nothing is audited")
  void noAuthenticationIs401() throws Exception {
    List<Endpoint> all = prepared(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID());

    for (Endpoint e : all) {
      assertThat(send(e, null).getStatus()).as(e.toString()).isEqualTo(401);
    }

    assertThat(owners.allCalls()).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC14-I06 AC-BC14-23 AC-BC14-26 INV-BC14-08 every endpoint answers 403 COMMON_FORBIDDEN to an administrative role it does not allow, with MFA: CONTENT_EDITOR everywhere, VERIFICATION_OFFICER and MATCHING_POLICY_OWNER where the endpoint is ADMIN only (officer-only and policy endpoints per package 12)")
  void wrongRoleIs403() throws Exception {
    UUID actor = UUID.randomUUID();
    List<Endpoint> all = prepared(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID());

    for (Endpoint e : all) {
      for (String role :
          List.of("CONTENT_EDITOR", "VERIFICATION_OFFICER", "MATCHING_POLICY_OWNER", "ADMIN")) {
        if (e.roles().contains(role)) {
          continue;
        }
        MockHttpServletResponse response = send(e, stubUser(actor, role, true));

        assertProblem(response, 403, "COMMON_FORBIDDEN");
      }
    }
    assertThat(owners.allCalls()).as("no owner call for a forbidden request").isEmpty();
    assertThat(auditRowsOf(actor)).isZero();
  }

  @Test
  @DisplayName(
      "T-BC14-I06 AC-BC14-26 an allowed administrative role WITHOUT MFA is 403 COMMON_MFA_REQUIRED on every endpoint; a role the endpoint does not allow without MFA is also COMMON_MFA_REQUIRED (the MFA filter runs first); no audit row")
  void withoutMfaIs403MfaRequired() throws Exception {
    UUID actor = UUID.randomUUID();
    List<Endpoint> all = prepared(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID());

    for (Endpoint e : all) {
      for (String role : e.roles()) {
        assertProblem(send(e, stubUser(actor, role, false)), 403, "COMMON_MFA_REQUIRED");
      }
      assertProblem(send(e, stubUser(actor, "CONTENT_EDITOR", false)), 403, "COMMON_MFA_REQUIRED");
    }

    assertThat(auditRowsOf(actor)).isZero();
  }

  @Test
  @DisplayName(
      "T-BC14-I06 AC-BC14-23 AC-BC14-26 every endpoint with an allowed role and MFA answers its success status (200, and 201 for POST /moderation-cases); the stub account holds every role the endpoint allows, one at a time")
  void allowedRoleWithMfaSucceeds() throws Exception {
    UUID employer = UUID.randomUUID();
    UUID job = UUID.randomUUID();
    UUID document = UUID.randomUUID();
    List<Endpoint> all = prepared(employer, job, document);

    for (Endpoint e : all) {
      for (String role : e.roles()) {
        seedQueue(employer);
        MockHttpServletResponse response = send(e, stubUser(UUID.randomUUID(), role, true));

        assertThat(response.getStatus())
            .as(e + " as " + role + ": " + response.getContentAsString())
            .isEqualTo(e.success());
      }
    }
  }

  @Test
  @DisplayName(
      "T-BC14-I06 INV-BC14-08 a caller holding several roles (CONTENT_EDITOR plus VERIFICATION_OFFICER) may use an officer endpoint but not an ADMIN-only one")
  void multipleRoles() throws Exception {
    UUID employer = UUID.randomUUID();
    prepared(employer, UUID.randomUUID(), UUID.randomUUID());
    String multi = stubUser(UUID.randomUUID(), "CONTENT_EDITOR,VERIFICATION_OFFICER", true);

    MockHttpServletResponse officerEndpoint =
        mvc.perform(
                MockMvcRequestBuilders.get(BASE + "/verification-queue").header(STUB_HEADER, multi))
            .andReturn()
            .getResponse();
    MockHttpServletResponse adminEndpoint =
        mvc.perform(MockMvcRequestBuilders.get(BASE + "/audit-entries").header(STUB_HEADER, multi))
            .andReturn()
            .getResponse();

    assertThat(officerEndpoint.getStatus()).isEqualTo(200);
    assertProblem(adminEndpoint, 403, "COMMON_FORBIDDEN");
  }
}
