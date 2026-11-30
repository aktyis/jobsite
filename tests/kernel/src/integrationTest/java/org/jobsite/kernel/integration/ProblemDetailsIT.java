package org.jobsite.kernel.integration;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;
import org.jobsite.buildingblocks.domain.ErrorKind;
import org.jobsite.kernel.integration.support.KernelIntegrationTest;
import org.jobsite.kernel.integration.support.KernelProblemController;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/** Foundations §9.1, §9.2: Result error → HTTP problem+json (K-70 … K-73). */
class ProblemDetailsIT extends KernelIntegrationTest {

  private static final HttpClient HTTP = HttpClient.newHttpClient();
  private static final ObjectMapper JSON = new ObjectMapper();
  private static final String BASE = "/api/v1/kernel-problems";

  static Stream<Arguments> kinds() {
    return Stream.of(
        Arguments.of(ErrorKind.VALIDATION, 400),
        Arguments.of(ErrorKind.UNAUTHENTICATED, 401),
        Arguments.of(ErrorKind.FORBIDDEN, 403),
        Arguments.of(ErrorKind.NOT_FOUND, 404),
        Arguments.of(ErrorKind.CONFLICT, 409),
        Arguments.of(ErrorKind.INVALID_STATE, 409),
        Arguments.of(ErrorKind.RATE_LIMITED, 429),
        Arguments.of(ErrorKind.UNAVAILABLE, 503));
  }

  private HttpResponse<String> get(String path, Map<String, String> headers) throws Exception {
    HttpRequest.Builder request =
        HttpRequest.newBuilder(URI.create("http://localhost:" + port + path)).GET();
    headers.forEach(request::header);
    return HTTP.send(request.build(), HttpResponse.BodyHandlers.ofString());
  }

  private HttpResponse<String> postJson(String path, String body) throws Exception {
    HttpRequest request =
        HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
            .header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(body))
            .build();
    return HTTP.send(request, HttpResponse.BodyHandlers.ofString());
  }

  private static void assertProblem(HttpResponse<String> response, int status, String code)
      throws Exception {
    assertThat(response.statusCode()).isEqualTo(status);
    assertThat(response.headers().firstValue("Content-Type").orElse(""))
        .startsWith("application/problem+json");
    JsonNode body = JSON.readTree(response.body());
    assertThat(body.path("code").asText()).isEqualTo(code);
    assertThat(body.path("status").asInt()).isEqualTo(status);
    assertThat(body.path("type").asText()).isEqualTo("urn:jobsite:problem:" + code);
    assertThat(UUID.fromString(body.path("correlationId").asText())).isNotNull();
  }

  @ParameterizedTest(name = "{0} -> {1}")
  @MethodSource("kinds")
  @DisplayName(
      "T-KRN-174 K-70 each ErrorKind maps to its §9.1 status with a problem+json body carrying code and correlationId")
  void kindMapsToStatus(ErrorKind kind, int status) throws Exception {
    HttpResponse<String> response = get(BASE + "/kinds/" + kind.name(), Map.of());

    assertProblem(response, status, KernelProblemController.codeOf(kind));
  }

  @Test
  @DisplayName("T-KRN-175 K-70 the problem body's correlationId is the request's X-Correlation-Id")
  void correlationIdInProblem() throws Exception {
    UUID correlation = UUID.randomUUID();

    HttpResponse<String> response =
        get(BASE + "/kinds/CONFLICT", Map.of("X-Correlation-Id", correlation.toString()));

    assertThat(JSON.readTree(response.body()).path("correlationId").asText())
        .isEqualTo(correlation.toString());
  }

  @Test
  @DisplayName(
      "T-KRN-176 K-71 an unexpected exception yields 500 COMMON_INTERNAL_ERROR without exception text in the body")
  void unexpectedException() throws Exception {
    HttpResponse<String> response = get(BASE + "/bug", Map.of());

    assertProblem(response, 500, "COMMON_INTERNAL_ERROR");
    assertThat(response.body())
        .doesNotContain(KernelProblemController.SECRET)
        .doesNotContain("IllegalStateException")
        .doesNotContain("org.jobsite");
  }

  @Test
  @DisplayName(
      "T-KRN-177 K-72 Bean Validation failures yield 400 COMMON_VALIDATION_FAILED listing each field")
  void beanValidation() throws Exception {
    HttpResponse<String> response = postJson(BASE + "/validated", "{\"label\":\" \",\"count\":0}");

    assertProblem(response, 400, "COMMON_VALIDATION_FAILED");
    JsonNode errors = JSON.readTree(response.body()).path("errors");
    assertThat(errors.isArray()).isTrue();
    List<String> fields = new ArrayList<>();
    errors.forEach(e -> {
      fields.add(e.path("field").asText());
      assertThat(e.path("code").asText()).isNotBlank();
      assertThat(e.path("message").asText()).isNotBlank();
    });
    assertThat(fields).containsExactlyInAnyOrder("label", "count");
  }

  @Test
  @DisplayName("T-KRN-178 K-73 detail is localized by Accept-Language: ar when a message exists")
  void arabicDetail() throws Exception {
    HttpResponse<String> response = get(BASE + "/localized", Map.of("Accept-Language", "ar"));

    assertProblem(response, 409, KernelProblemController.LOCALIZED_CODE);
    assertThat(JSON.readTree(response.body()).path("detail").asText()).isEqualTo("تفاصيل بالعربية");
  }

  @Test
  @DisplayName("T-KRN-179 K-73 Accept-Language: en (and no header) gives the English message")
  void englishDetail() throws Exception {
    HttpResponse<String> en = get(BASE + "/localized", Map.of("Accept-Language", "en"));
    HttpResponse<String> none = get(BASE + "/localized", Map.of());

    assertThat(JSON.readTree(en.body()).path("detail").asText())
        .isEqualTo("Localized English detail.");
    assertThat(JSON.readTree(none.body()).path("detail").asText())
        .isEqualTo("Localized English detail.");
  }

  @Test
  @DisplayName("T-KRN-180 K-73 without a message for the code, detail falls back to Error.message")
  void fallbackDetail() throws Exception {
    HttpResponse<String> response = get(BASE + "/kinds/CONFLICT", Map.of("Accept-Language", "ar"));

    assertThat(JSON.readTree(response.body()).path("detail").asText())
        .isEqualTo("Fixture failure of kind CONFLICT.");
  }
}
