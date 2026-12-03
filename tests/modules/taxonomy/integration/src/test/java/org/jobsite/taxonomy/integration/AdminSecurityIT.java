package org.jobsite.taxonomy.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.stream.Stream;
import org.jobsite.taxonomy.integration.support.TaxonomyIntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * Slice S2 — admin endpoints need ADMIN with MFA, reads are open (§12; Foundations §8.2, §8.4;
 * INV-14; AC-10).
 */
class AdminSecurityIT extends TaxonomyIntegrationTest {

  private static final String JOB_SEEKER_HEADER =
      "00000000-0000-4000-a000-000000005e01;roles=JOB_SEEKER";
  private static final String ADMIN_NO_MFA_HEADER =
      "00000000-0000-4000-a000-00000000ad01;roles=ADMIN;mfa=false";
  private static final String CHANGE_SET = "/api/v1/taxonomy-change-sets/current";

  @Autowired ObjectMapper objectMapper;

  @BeforeEach
  void fresh() {
    resetToBaseline();
  }

  private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder b, String body) {
    return b.contentType(MediaType.APPLICATION_JSON).content(body);
  }

  /** Every admin endpoint of §12, with a valid request so only authorization can fail. */
  static Stream<Arguments> adminEndpoints() {
    MockMultipartFile csv =
        new MockMultipartFile(
            "file",
            "skills.csv",
            "text/csv",
            ("code,label_ar,label_en,skill_type,synonyms_ar,synonyms_en,external_ref\n"
                    + "SEC-CSV,أ,A,HARD,,,\n")
                .getBytes(StandardCharsets.UTF_8));
    return Stream.of(
        Arguments.of("GET change set", get(CHANGE_SET)),
        Arguments.of(
            "POST skill",
            json(
                post(CHANGE_SET + "/skills"),
                "{\"code\":\"SEC-1\",\"labelAr\":\"أ\",\"labelEn\":\"A\",\"skillType\":\"HARD\","
                    + "\"synonyms\":[],\"externalRef\":null}")),
        Arguments.of(
            "POST occupation",
            json(
                post(CHANGE_SET + "/occupations"),
                "{\"code\":\"SEC-O\",\"labelAr\":\"أ\",\"labelEn\":\"A\",\"parentCode\":null,"
                    + "\"externalRef\":null}")),
        Arguments.of(
            "POST training program",
            json(
                post(CHANGE_SET + "/training-programs"),
                "{\"code\":\"SEC-T\",\"labelAr\":\"أ\",\"labelEn\":\"A\",\"provider\":null}")),
        Arguments.of(
            "POST reference item",
            json(
                post(CHANGE_SET + "/reference-lists/INDUSTRY/items"),
                "{\"code\":\"SEC-I\",\"labelAr\":\"أ\",\"labelEn\":\"A\",\"order\":1,"
                    + "\"attributes\":{}}")),
        Arguments.of(
            "POST rename",
            json(
                post(CHANGE_SET + "/renames"),
                "{\"itemType\":\"SKILL\",\"code\":\"SEC-1\",\"labelAr\":\"أ\",\"labelEn\":\"A\"}")),
        Arguments.of(
            "POST synonym change",
            json(
                post(CHANGE_SET + "/synonym-changes"),
                "{\"skillCode\":\"SEC-1\",\"synonyms\":[{\"language\":\"EN\",\"term\":\"x\"}]}")),
        Arguments.of(
            "POST retirement",
            json(
                post(CHANGE_SET + "/retirements"),
                "{\"itemType\":\"SKILL\",\"code\":\"SEC-1\",\"replacedBy\":null}")),
        Arguments.of(
            "POST reference item change",
            json(
                post(CHANGE_SET + "/reference-item-changes"),
                "{\"listKey\":\"GOVERNORATE\",\"code\":\"PS-GZA\",\"order\":13,"
                    + "\"attributes\":null}")),
        Arguments.of("DELETE proposal", delete(CHANGE_SET + "/proposals/" + UUID.randomUUID())),
        Arguments.of(
            "POST import",
            multipart("/api/v1/taxonomy-imports").file(csv).param("itemType", "SKILL")),
        Arguments.of("GET export", get("/api/v1/taxonomy-exports").param("itemType", "SKILL")),
        Arguments.of("POST release", post("/api/v1/taxonomy-releases")));
  }

  private JsonNode problem(MockHttpServletResponse response) throws Exception {
    assertThat(response.getContentType()).startsWith("application/problem+json");
    return objectMapper.readTree(response.getContentAsByteArray());
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("adminEndpoints")
  @DisplayName(
      "T-BC02-I11 AC-BC02-10 an admin endpoint called with roles=ADMIN;mfa=false answers 403 COMMON_MFA_REQUIRED")
  void adminWithoutMfa(String name, MockHttpServletRequestBuilder request) throws Exception {
    MockHttpServletResponse response =
        mvc.perform(request.header(STUB_HEADER, ADMIN_NO_MFA_HEADER)).andReturn().getResponse();

    assertThat(response.getStatus()).isEqualTo(403);
    assertThat(problem(response).path("code").asText()).isEqualTo("COMMON_MFA_REQUIRED");
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("adminEndpoints")
  @DisplayName(
      "T-BC02-I11 AC-BC02-10 an admin endpoint called with roles=JOB_SEEKER answers 403 COMMON_FORBIDDEN")
  void jobSeekerForbidden(String name, MockHttpServletRequestBuilder request) throws Exception {
    MockHttpServletResponse response =
        mvc.perform(request.header(STUB_HEADER, JOB_SEEKER_HEADER)).andReturn().getResponse();

    assertThat(response.getStatus()).isEqualTo(403);
    assertThat(problem(response).path("code").asText()).isEqualTo("COMMON_FORBIDDEN");
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("adminEndpoints")
  @DisplayName(
      "AC-BC02-10 an admin endpoint called without credentials answers 401 COMMON_UNAUTHENTICATED")
  void guestUnauthenticated(String name, MockHttpServletRequestBuilder request) throws Exception {
    MockHttpServletResponse response = mvc.perform(request).andReturn().getResponse();

    assertThat(response.getStatus()).isEqualTo(401);
    assertThat(problem(response).path("code").asText()).isEqualTo("COMMON_UNAUTHENTICATED");
  }

  @Test
  @DisplayName(
      "AC-BC02-10 an ADMIN with MFA may propose: POST skill answers 201 with the proposal id")
  void adminWithMfaAllowed() throws Exception {
    MockHttpServletResponse response =
        mvc.perform(
                json(
                        post(CHANGE_SET + "/skills"),
                        "{\"code\":\"SEC-OK\",\"labelAr\":\"أ\",\"labelEn\":\"A\","
                            + "\"skillType\":\"HARD\",\"synonyms\":[],\"externalRef\":null}")
                    .header(STUB_HEADER, ADMIN_HEADER))
            .andReturn()
            .getResponse();

    assertThat(response.getStatus()).isEqualTo(201);
    UUID proposalId =
        UUID.fromString(
            objectMapper.readTree(response.getContentAsByteArray()).path("proposalId").asText());
    assertThat(administration.currentChangeSet().value().proposals())
        .singleElement()
        .satisfies(p -> {
          assertThat(p.proposalId()).isEqualTo(proposalId);
          assertThat(p.proposedBy()).isEqualTo(ADMIN.userAccountId());
        });
  }

  static Stream<String> readEndpoints() {
    return Stream.of(
        "/api/v1/skills?q=sec&lang=en",
        "/api/v1/skills/SEC-READ",
        "/api/v1/occupations?q=sec&lang=en",
        "/api/v1/training-programs?q=sec&lang=ar",
        "/api/v1/reference-lists/GOVERNORATE",
        "/api/v1/reference-lists/LANGUAGE_LEVEL?includeRetired=true",
        "/api/v1/taxonomy-releases?page=0&size=20",
        "/api/v1/taxonomy-releases/current",
        "/api/v1/taxonomy-releases/1");
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("readEndpoints")
  @DisplayName("AC-BC02-10 read endpoints answer 200 to a GUEST and to a JOB_SEEKER")
  void readsAreOpen(String path) throws Exception {
    givenReleaseWithSkill("SEC-READ");

    assertThat(mvc.perform(get(path)).andReturn().getResponse().getStatus())
        .as("GUEST %s", path)
        .isEqualTo(200);
    assertThat(
            mvc.perform(get(path).header(STUB_HEADER, JOB_SEEKER_HEADER))
                .andReturn()
                .getResponse()
                .getStatus())
        .as("JOB_SEEKER %s", path)
        .isEqualTo(200);
  }
}
