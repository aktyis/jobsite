package org.jobsite.content.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Instant;
import java.util.UUID;
import org.jobsite.content.integration.support.ContentIntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * T-BC06-I04 — editor endpoints under {@code /api/v1/admin/**} (package §12, C-2): CONTENT_EDITOR
 * or ADMIN with MFA (INV-08; Foundations §8.2, §8.4 AdminMfaFilter).
 */
class AdminFeedbackSecurityIT extends ContentIntegrationTest {

  private static final String LIST = "/api/v1/admin/help-feedback-summaries";
  private static final String SUMMARY = "/api/v1/admin/help-articles/301/feedback-summary";

  @BeforeEach
  void seedFeedback() {
    jdbc.sql("DELETE FROM content.help_feedback").update();
    Instant t = Instant.parse("2026-12-08T10:00:00Z");
    insert("301", true, null, t);
    insert("301", true, null, t.plusSeconds(1));
    insert("301", true, "clear", t.plusSeconds(2));
    insert("301", false, "unclear", t.plusSeconds(3));
    insert("304", false, "outdated", t.plusSeconds(4));
  }

  private void insert(String ref, boolean helpful, String comment, Instant at) {
    jdbc.sql(
            "INSERT INTO content.help_feedback (feedback_id, help_article_ref, helpful, comment,"
                + " comment_language, submitted_at) VALUES (?, ?, ?, ?, ?, ?)")
        .param(1, UUID.randomUUID())
        .param(2, ref)
        .param(3, helpful)
        .param(4, comment)
        .param(5, comment == null ? null : "en")
        .param(6, java.sql.Timestamp.from(at))
        .update();
  }

  private MockHttpServletResponse call(MockHttpServletRequestBuilder request, String header)
      throws Exception {
    if (header != null) {
      request.header(STUB_USER, header);
    }
    return mvc.perform(request).andReturn().getResponse();
  }

  private MockHttpServletRequestBuilder list() {
    return get(LIST).param("sort", "notHelpfulRatio").param("page", "0").param("size", "10");
  }

  @Test
  @DisplayName("T-BC06-I04 AC-BC06-17 JOB_SEEKER → 403 COMMON_FORBIDDEN on both admin endpoints")
  void jobSeekerForbidden() throws Exception {
    assertProblem(call(list(), JOB_SEEKER), 403, "COMMON_FORBIDDEN");
    assertProblem(call(get(SUMMARY), JOB_SEEKER), 403, "COMMON_FORBIDDEN");
  }

  @Test
  @DisplayName(
      "T-BC06-I04 AC-BC06-17 CONTENT_EDITOR with mfa=false → 403 COMMON_MFA_REQUIRED on both admin endpoints")
  void editorWithoutMfa() throws Exception {
    assertProblem(call(list(), EDITOR_NO_MFA), 403, "COMMON_MFA_REQUIRED");
    assertProblem(call(get(SUMMARY), EDITOR_NO_MFA), 403, "COMMON_MFA_REQUIRED");
  }

  @Test
  @DisplayName("AC-BC06-17 no credentials → 401 COMMON_UNAUTHENTICATED")
  void guestUnauthenticated() throws Exception {
    assertProblem(call(list(), null), 401, "COMMON_UNAUTHENTICATED");
  }

  @Test
  @DisplayName(
      "T-BC06-I04 AC-BC06-17 CONTENT_EDITOR with mfa=true → 200 page, highest not-helpful ratio first")
  void editorWithMfa() throws Exception {
    MockHttpServletResponse response = call(list(), EDITOR_MFA);

    assertStatus(response, 200);
    JsonNode json = body(response);
    assertThat(json.path("totalItems").asLong()).isEqualTo(2);
    assertThat(json.path("items").get(0).path("ref").asText()).isEqualTo("304");
    assertThat(json.path("items").get(1).path("ref").asText()).isEqualTo("301");
  }

  @Test
  @DisplayName(
      "AC-BC06-17 ADMIN with mfa=true reads the per-article summary: counts, ratio, recent comments")
  void adminSummary() throws Exception {
    MockHttpServletResponse response = call(get(SUMMARY).param("recentComments", "5"), ADMIN_MFA);

    assertStatus(response, 200);
    JsonNode json = body(response);
    assertThat(json.path("ref").asText()).isEqualTo("301");
    assertThat(json.path("helpfulCount").asLong()).isEqualTo(3);
    assertThat(json.path("notHelpfulCount").asLong()).isEqualTo(1);
    assertThat(json.path("helpfulRatio").asDouble()).isCloseTo(0.75, within(1e-9));
    assertThat(json.path("recentComments")).hasSize(2);
    assertThat(json.path("recentComments").get(0).path("comment").asText()).isEqualTo("unclear");
  }
}
