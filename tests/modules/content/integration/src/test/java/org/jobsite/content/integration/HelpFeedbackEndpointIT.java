package org.jobsite.content.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;
import org.jobsite.content.integration.support.ContentIntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;

/**
 * T-BC06-I03 — {@code POST /api/v1/help-articles/{ref}/feedback} as a guest (package §14.1, §12;
 * AC-16; INV-07, INV-11; P3-HTTP-STATUS 422). The help article is looked up in the WireMock CMS by
 * its ref (Strapi id).
 */
class HelpFeedbackEndpointIT extends ContentIntegrationTest {

  @BeforeEach
  void noFeedback() {
    jdbc.sql("DELETE FROM content.help_feedback").update();
  }

  private MockHttpServletResponse postFeedback(String ref, String json) throws Exception {
    return mvc.perform(
            post("/api/v1/help-articles/" + ref + "/feedback")
                .contentType(MediaType.APPLICATION_JSON)
                .content(json))
        .andReturn()
        .getResponse();
  }

  @Test
  @DisplayName(
      "T-BC06-I03 AC-BC06-16 guest POST with helpful=false and an Arabic comment → 201 {feedbackId}; row persisted without user data; outbox empty")
  void guestFeedbackPersisted() throws Exception {
    Instant before = Instant.now().minus(Duration.ofSeconds(5));
    MockHttpServletResponse response =
        postFeedback(
            "301", "{\"helpful\":false,\"comment\":\"الرمز لم يصل\",\"commentLanguage\":\"ar\"}");

    assertStatus(response, 201);
    UUID id = UUID.fromString(body(response).path("feedbackId").asText());
    Map<String, Object> row =
        jdbc.sql("SELECT * FROM content.help_feedback WHERE feedback_id = ?")
            .param(1, id)
            .query()
            .singleRow();
    assertThat(row)
        .containsOnlyKeys(
            "feedback_id",
            "help_article_ref",
            "helpful",
            "comment",
            "comment_language",
            "submitted_at");
    assertThat(row.get("help_article_ref")).isEqualTo("301");
    assertThat(row.get("helpful")).isEqualTo(false);
    assertThat(row.get("comment")).isEqualTo("الرمز لم يصل");
    assertThat(row.get("comment_language").toString()).isEqualToIgnoringCase("ar");
    Instant submitted = toInstant(row.get("submitted_at"));
    assertThat(submitted).isAfter(before).isBefore(Instant.now().plusSeconds(5));
    assertThat(count("SELECT count(*) FROM content.outbox")).isZero();
  }

  @Test
  @DisplayName("T-BC06-I03 AC-BC06-16 helpful=true without a comment → 201")
  void yesWithoutComment() throws Exception {
    assertStatus(postFeedback("301", "{\"helpful\":true}"), 201);
    assertThat(count("SELECT count(*) FROM content.help_feedback WHERE comment IS NULL")).isOne();
  }

  @Test
  @DisplayName(
      "AC-BC06-16 unknown ref → 404 CONTENT_HELP_ARTICLE_NOT_FOUND; retired ref → 404; nothing stored")
  void unknownAndRetired() throws Exception {
    assertProblem(postFeedback("999", "{\"helpful\":true}"), 404, "CONTENT_HELP_ARTICLE_NOT_FOUND");
    assertProblem(postFeedback("302", "{\"helpful\":true}"), 404, "CONTENT_HELP_ARTICLE_NOT_FOUND");
    assertThat(count("SELECT count(*) FROM content.help_feedback")).isZero();
  }

  @Test
  @DisplayName(
      "INV-07 a 501-character comment → 422 CONTENT_FEEDBACK_COMMENT_TOO_LONG; nothing stored")
  void commentTooLong() throws Exception {
    assertProblem(
        postFeedback(
            "301",
            "{\"helpful\":false,\"comment\":\""
                + "x".repeat(501)
                + "\",\"commentLanguage\":\"en\"}"),
        422,
        "CONTENT_FEEDBACK_COMMENT_TOO_LONG");
    assertThat(count("SELECT count(*) FROM content.help_feedback")).isZero();
  }

  @Test
  @DisplayName("slice plan S6: a request without helpful → 400")
  void missingHelpful() throws Exception {
    assertStatus(
        postFeedback("301", "{\"comment\":\"no rating\",\"commentLanguage\":\"en\"}"), 400);
    assertThat(count("SELECT count(*) FROM content.help_feedback")).isZero();
  }

  private static Instant toInstant(Object value) {
    if (value instanceof java.sql.Timestamp t) {
      return t.toInstant();
    }
    if (value instanceof OffsetDateTime o) {
      return o.toInstant();
    }
    return Instant.parse(value.toString());
  }
}
