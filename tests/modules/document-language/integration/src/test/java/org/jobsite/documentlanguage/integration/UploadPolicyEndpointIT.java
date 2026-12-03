package org.jobsite.documentlanguage.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.ArrayList;
import java.util.List;
import org.jobsite.documentlanguage.integration.support.DocumentLanguageIntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletResponse;

/** Slice S1 — GET /api/v1/document-upload-policies[/{purpose}] as a guest (§12; AC-06, AC-12). */
class UploadPolicyEndpointIT extends DocumentLanguageIntegrationTest {

  private static final long MB = 1024L * 1024L;

  private MockHttpServletResponse guestGet(String path) throws Exception {
    return mvc.perform(get(path)).andReturn().getResponse();
  }

  private static List<String> texts(JsonNode array) {
    List<String> out = new ArrayList<>();
    array.forEach(n -> out.add(n.asText()));
    return out;
  }

  @Test
  @DisplayName(
      "T-BC03-I07 AC-BC03-06 AC-BC03-12 guest GET /document-upload-policies/CV → 200 with PDF/DOCX/TXT, 5 MB, maxFilesPerOwner null")
  void cvPolicy() throws Exception {
    MockHttpServletResponse response = guestGet("/api/v1/document-upload-policies/CV");

    assertThat(response.getStatus()).as(response.getContentAsString()).isEqualTo(200);
    JsonNode body = body(response);
    assertThat(body.path("purpose").asText()).isEqualTo("CV");
    assertThat(texts(body.path("allowedContentTypes")))
        .containsExactlyInAnyOrder(
            "application/pdf",
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            "text/plain");
    assertThat(body.path("maxSizeBytes").asLong()).isEqualTo(5 * MB);
    assertThat(body.path("maxFilesPerOwner").isNull()).isTrue();
    assertThat(body.path("allowedExtensions").isArray()).isTrue();
  }

  @Test
  @DisplayName(
      "T-BC03-I07 AC-BC03-06 AC-BC03-12 guest GET /document-upload-policies/COMPANY_IMAGE → 200 with PNG/JPEG, 2 MB, maxFilesPerOwner=10")
  void companyImagePolicy() throws Exception {
    MockHttpServletResponse response = guestGet("/api/v1/document-upload-policies/COMPANY_IMAGE");

    assertThat(response.getStatus()).as(response.getContentAsString()).isEqualTo(200);
    JsonNode body = body(response);
    assertThat(body.path("purpose").asText()).isEqualTo("COMPANY_IMAGE");
    assertThat(texts(body.path("allowedContentTypes")))
        .containsExactlyInAnyOrder("image/png", "image/jpeg");
    assertThat(body.path("maxSizeBytes").asLong()).isEqualTo(2 * MB);
    assertThat(body.path("maxFilesPerOwner").asInt()).isEqualTo(10);
  }

  @Test
  @DisplayName("AC-BC03-06 guest GET /document-upload-policies → 200 with the 5 purposes")
  void listAll() throws Exception {
    MockHttpServletResponse response = guestGet("/api/v1/document-upload-policies");

    assertThat(response.getStatus()).as(response.getContentAsString()).isEqualTo(200);
    JsonNode body = body(response);
    assertThat(body.isArray()).isTrue();
    List<String> purposes = new ArrayList<>();
    body.forEach(n -> purposes.add(n.path("purpose").asText()));
    assertThat(purposes)
        .containsExactlyInAnyOrder(
            "CV", "SUPPLEMENTARY_DOCUMENT", "COMPANY_DOCUMENT", "COMPANY_LOGO", "COMPANY_IMAGE");
  }

  @Test
  @DisplayName(
      "BC-03 §12 GET /document-upload-policies/{unknown} → 404 DOCUMENT_LANGUAGE_UNKNOWN_PURPOSE")
  void unknownPurpose() throws Exception {
    assertProblem(
        guestGet("/api/v1/document-upload-policies/PASSPORT"),
        404,
        "DOCUMENT_LANGUAGE_UNKNOWN_PURPOSE");
  }
}
