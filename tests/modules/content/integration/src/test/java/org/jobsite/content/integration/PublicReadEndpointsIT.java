package org.jobsite.content.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.jobsite.content.integration.support.ContentIntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * Audit S-2 — the remaining public reads of package §12 against the WireMock CMS: news detail
 * ({@code availableLanguages}, AC-02 at REST level), news and help search, context help, guided
 * tours and policy pages (kebab-case path keys), {@code Cache-Control} on every 200, default {@code
 * lang} from {@code Accept-Language}, and 400 / 404 codes. Also pins the Strapi shapes of {@code
 * context-helps}, {@code guided-tours}, {@code policy-pages} (TS-13).
 */
class PublicReadEndpointsIT extends ContentIntegrationTest {

  private MockHttpServletResponse call(MockHttpServletRequestBuilder request) throws Exception {
    return mvc.perform(request).andReturn().getResponse();
  }

  private JsonNode ok(MockHttpServletRequestBuilder request) throws Exception {
    MockHttpServletResponse r = call(request);
    assertStatus(r, 200);
    assertThat(r.getHeader("Cache-Control")).contains("public").contains("max-age=60");
    return body(r);
  }

  private static List<String> texts(JsonNode array, String field) {
    List<String> out = new ArrayList<>();
    array.forEach(n -> out.add(n.path(field).asText()));
    return out;
  }

  // ------------------------------------------------------------------ news

  @Test
  @DisplayName(
      "AC-BC06-02 GET /news-articles/{slug}?lang=ar → 200 AR version with availableLanguages [ar, en] and sanitized bodyHtml")
  void newsDetail() throws Exception {
    JsonNode json = ok(get("/api/v1/news-articles/vocational-training-week").param("lang", "ar"));

    assertThat(json.path("slug").asText()).isEqualTo("vocational-training-week");
    assertThat(json.path("language").asText()).isEqualToIgnoringCase("ar");
    assertThat(json.path("title").asText()).isEqualTo("أسبوع التدريب المهني ينطلق");
    List<String> langs = new ArrayList<>();
    json.path("availableLanguages").forEach(l -> langs.add(l.asText().toLowerCase(Locale.ROOT)));
    assertThat(langs).containsExactlyInAnyOrder("ar", "en");
    assertThat(json.path("bodyHtml").asText()).contains("دورات مجانية");
    assertThat(json.path("media")).hasSize(1);
  }

  @Test
  @DisplayName(
      "AC-BC06-05 GET /news-articles with from after to or a blank q → 400 CONTENT_INVALID_QUERY")
  void newsSearchInvalid() throws Exception {
    assertProblem(
        call(
            get("/api/v1/news-articles")
                .param("from", "2026-12-06")
                .param("to", "2026-12-03")
                .param("lang", "en")),
        400,
        "CONTENT_INVALID_QUERY");
    assertProblem(
        call(get("/api/v1/news-articles").param("q", "   ").param("lang", "en")),
        400,
        "CONTENT_INVALID_QUERY");
    assertProblem(
        call(get("/api/v1/news-articles").param("size", "101").param("lang", "en")),
        400,
        "CONTENT_INVALID_QUERY");
  }

  // ------------------------------------------------------------------ help

  @Test
  @DisplayName(
      "AC-BC06-10 GET /help-articles?kind=FAQ → 200 page with the FAQ; retired and draft items never listed")
  void helpSearch() throws Exception {
    JsonNode json = ok(get("/api/v1/help-articles").param("kind", "FAQ").param("lang", "en"));

    assertThat(slugs(json.path("items")))
        .contains("faq-registration-otp")
        .doesNotContain("old-cv-upload-guide", "draft-help-article");
    assertThat(json.has("totalItems")).isTrue();
  }

  @Test
  @DisplayName("GET /help-articles with a keyword over 100 characters → 400 CONTENT_INVALID_QUERY")
  void helpSearchInvalid() throws Exception {
    assertProblem(
        call(get("/api/v1/help-articles").param("q", "a".repeat(101)).param("lang", "en")),
        400,
        "CONTENT_INVALID_QUERY");
  }

  // ------------------------------------------------------------------ context help

  @Test
  @DisplayName(
      "AC-BC06-13 GET /context-help field-level → 200 salaryRange help; unknown field → page-level help")
  void contextHelp() throws Exception {
    JsonNode field =
        ok(
            get("/api/v1/context-help")
                .param("pageKey", "job-posting-form")
                .param("fieldKey", "salaryRange")
                .param("lang", "en"));
    assertThat(field.path("fieldKey").asText()).isEqualTo("salaryRange");
    assertThat(field.path("title").asText()).isEqualTo("Salary range");

    JsonNode page =
        ok(
            get("/api/v1/context-help")
                .param("pageKey", "job-posting-form")
                .param("fieldKey", "benefits")
                .param("lang", "ar"));
    assertThat(page.path("fieldKey").isNull() || page.path("fieldKey").isMissingNode()).isTrue();
    assertThat(page.path("title").asText()).isEqualTo("نشر وظيفة");
  }

  @Test
  @DisplayName(
      "AC-BC06-13 GET /context-help for an unknown page → 404 CONTENT_NOT_FOUND; without pageKey → 400")
  void contextHelpErrors() throws Exception {
    assertProblem(
        call(get("/api/v1/context-help").param("pageKey", "no-such-page").param("lang", "en")),
        404,
        "CONTENT_NOT_FOUND");
    assertStatus(call(get("/api/v1/context-help").param("lang", "en")), 400);
  }

  // ------------------------------------------------------------------ tours

  @Test
  @DisplayName(
      "AC-BC06-18 GET /guided-tours?role=JOB_SEEKER → seeker tour + ALL tour, steps ordered; unknown role → 400")
  void guidedTours() throws Exception {
    JsonNode tours =
        ok(get("/api/v1/guided-tours").param("role", "JOB_SEEKER").param("lang", "en"));

    assertThat(texts(tours, "tourKey"))
        .containsExactlyInAnyOrder("seeker-first-steps", "help-center-tour");
    for (JsonNode t : tours) {
      if (t.path("tourKey").asText().equals("seeker-first-steps")) {
        assertThat(texts(t.path("steps"), "order")).containsExactly("1", "2", "3");
      }
    }
    assertStatus(
        call(get("/api/v1/guided-tours").param("role", "NOBODY").param("lang", "en")), 400);
  }

  // ------------------------------------------------------------------ policy pages

  @Test
  @DisplayName(
      "AC-BC06-21 GET /policy-pages/privacy-policy?lang=en → 200 title, sanitized body, lastUpdatedAt")
  void privacyPolicy() throws Exception {
    JsonNode json = ok(get("/api/v1/policy-pages/privacy-policy").param("lang", "en"));

    assertThat(json.path("title").asText()).isEqualTo("Privacy policy");
    assertThat(json.path("bodyHtml").asText())
        .contains("two years")
        .contains("Contact the data officer.")
        .doesNotContainIgnoringCase("<script")
        .doesNotContainIgnoringCase("onclick");
    assertThat(Instant.parse(json.path("lastUpdatedAt").asText()))
        .isEqualTo(Instant.parse("2026-11-08T10:00:00Z"));
  }

  @Test
  @DisplayName("AC-BC06-21 GET /policy-pages/cookie-policy?lang=ar → 200 Arabic cookie policy")
  void cookiePolicyArabic() throws Exception {
    JsonNode json = ok(get("/api/v1/policy-pages/cookie-policy").param("lang", "ar"));

    assertThat(json.path("title").asText()).isEqualTo("سياسة ملفات الارتباط");
  }

  @Test
  @DisplayName("§12 Accept-Language: ar without lang → the Arabic version")
  void acceptLanguageDefault() throws Exception {
    JsonNode json = ok(get("/api/v1/policy-pages/privacy-policy").header("Accept-Language", "ar"));

    assertThat(json.path("title").asText()).isEqualTo("سياسة الخصوصية");
  }

  @Test
  @DisplayName("§12 GET /policy-pages/{unknown} → 404 CONTENT_NOT_FOUND")
  void unknownPolicyPage() throws Exception {
    assertProblem(
        call(get("/api/v1/policy-pages/terms-of-use").param("lang", "en")),
        404,
        "CONTENT_NOT_FOUND");
  }
}
