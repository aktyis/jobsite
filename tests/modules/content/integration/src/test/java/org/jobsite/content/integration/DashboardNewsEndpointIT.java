package org.jobsite.content.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import com.fasterxml.jackson.databind.JsonNode;
import org.jobsite.content.integration.support.ContentIntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * T-BC06-I07 — {@code GET /api/v1/dashboard-news} with the stub security header (package §12;
 * AC-03, AC-24): the audience role comes from the kernel Actor; 401 without credentials, 403 for
 * other roles (DoD-5).
 */
class DashboardNewsEndpointIT extends ContentIntegrationTest {

  private MockHttpServletResponse dashboard(MockHttpServletRequestBuilder request, String header)
      throws Exception {
    request.param("lang", "en").param("limit", "10");
    if (header != null) {
      request.header(STUB_USER, header);
    }
    return mvc.perform(request).andReturn().getResponse();
  }

  @Test
  @DisplayName(
      "T-BC06-I07 AC-BC06-03 AC-BC06-24 roles=EMPLOYER_OWNER → employer-audience news, no seeker news, fallbackUsed false")
  void employerOwner() throws Exception {
    MockHttpServletResponse r = dashboard(get("/api/v1/dashboard-news"), EMPLOYER_OWNER);

    assertStatus(r, 200);
    JsonNode json = body(r);
    assertThat(slugs(json.path("items")))
        .contains("employer-hiring-subsidy")
        .doesNotContain("ict-jobs-fair", "draft-cms-announcement");
    assertThat(json.path("fallbackUsed").asBoolean()).isFalse();
  }

  @Test
  @DisplayName("AC-BC06-24 roles=EMPLOYER_RECRUITER → employer-audience news")
  void employerRecruiter() throws Exception {
    MockHttpServletResponse r = dashboard(get("/api/v1/dashboard-news"), EMPLOYER_RECRUITER);

    assertStatus(r, 200);
    assertThat(slugs(body(r).path("items"))).contains("employer-hiring-subsidy");
  }

  @Test
  @DisplayName("AC-BC06-03 roles=JOB_SEEKER, sector=ICT → ICT seeker news, no employer news")
  void seekerSector() throws Exception {
    MockHttpServletResponse r =
        dashboard(get("/api/v1/dashboard-news").param("sector", "ICT"), JOB_SEEKER);

    assertStatus(r, 200);
    assertThat(slugs(body(r).path("items")))
        .contains("ict-jobs-fair")
        .doesNotContain("employer-hiring-subsidy");
  }

  @Test
  @DisplayName(
      "AC-BC06-04 roles=JOB_SEEKER in a sector without targeted news → general news, fallbackUsed true")
  void seekerFallback() throws Exception {
    MockHttpServletResponse r =
        dashboard(get("/api/v1/dashboard-news").param("sector", "AGRICULTURE"), JOB_SEEKER);

    assertStatus(r, 200);
    JsonNode json = body(r);
    assertThat(json.path("fallbackUsed").asBoolean()).isTrue();
    assertThat(slugs(json.path("items")))
        .contains("vocational-training-week")
        .doesNotContain("ict-jobs-fair", "employer-hiring-subsidy");
  }

  @Test
  @DisplayName("T-BC06-I07 no credentials → 401 COMMON_UNAUTHENTICATED")
  void unauthenticated() throws Exception {
    assertProblem(dashboard(get("/api/v1/dashboard-news"), null), 401, "COMMON_UNAUTHENTICATED");
  }

  @Test
  @DisplayName("T-BC06-I07 roles=ADMIN (mfa) → 403 COMMON_FORBIDDEN")
  void adminForbidden() throws Exception {
    assertProblem(dashboard(get("/api/v1/dashboard-news"), ADMIN_MFA), 403, "COMMON_FORBIDDEN");
  }
}
