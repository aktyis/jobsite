package org.jobsite.taxonomy.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.taxonomy.integration.support.TaxonomyIntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * Controller tests (Foundations §10.5): success and error status + problem+json {@code code} of the
 * §12 endpoints, exactly as the package lists them.
 */
class RestEndpointsIT extends TaxonomyIntegrationTest {

  private static final String CHANGE_SET = "/api/v1/taxonomy-change-sets/current";

  @Autowired ObjectMapper objectMapper;

  @BeforeEach
  void fresh() {
    resetToBaseline();
  }

  private MockHttpServletResponse perform(MockHttpServletRequestBuilder request) throws Exception {
    return mvc.perform(request).andReturn().getResponse();
  }

  private MockHttpServletResponse asAdmin(MockHttpServletRequestBuilder request) throws Exception {
    return perform(request.header(STUB_HEADER, ADMIN_HEADER));
  }

  private MockHttpServletResponse postAsAdmin(String path, String json) throws Exception {
    return asAdmin(post(path).contentType(MediaType.APPLICATION_JSON).content(json));
  }

  private JsonNode body(MockHttpServletResponse response) throws Exception {
    return objectMapper.readTree(response.getContentAsByteArray());
  }

  private void assertProblem(MockHttpServletResponse response, int status, String code)
      throws Exception {
    assertThat(response.getStatus()).as(response.getContentAsString()).isEqualTo(status);
    assertThat(response.getContentType()).startsWith("application/problem+json");
    assertThat(body(response).path("code").asText()).isEqualTo(code);
  }

  private static String skillJson(String code, String labelAr, String labelEn, String synonymEn) {
    String synonyms =
        synonymEn == null ? "[]" : "[{\"language\":\"EN\",\"term\":\"" + synonymEn + "\"}]";
    return "{\"code\":\""
        + code
        + "\",\"labelAr\":"
        + (labelAr == null ? "null" : "\"" + labelAr + "\"")
        + ",\"labelEn\":\""
        + labelEn
        + "\",\"skillType\":\"HARD\",\"synonyms\":"
        + synonyms
        + ",\"externalRef\":null}";
  }

  private static String occupationJson(String code, String parent) {
    return "{\"code\":\""
        + code
        + "\",\"labelAr\":\"مهنة\",\"labelEn\":\"Occupation\",\"parentCode\":"
        + (parent == null ? "null" : "\"" + parent + "\"")
        + ",\"externalRef\":null}";
  }

  private static String referenceItemJson(String code, int order, String attributes) {
    return "{\"code\":\""
        + code
        + "\",\"labelAr\":\"بند\",\"labelEn\":\"Item\",\"order\":"
        + order
        + ",\"attributes\":"
        + attributes
        + "}";
  }

  @Nested
  class Reads {

    @Test
    @DisplayName("AC-BC02-02 §12 GET /skills?q&lang&type filters by skill type")
    void typeFilter() throws Exception {
      givenProposedSkill("REST-HARD", "مهارة", "Skill hard");
      var soft =
          commandBus.send(
              new org.jobsite.taxonomy.application.command.ProposeAddSkillCommand(
                  "REST-SOFT",
                  "مهارة لينة",
                  "Skill soft",
                  org.jobsite.taxonomy.contracts.api.SkillType.SOFT,
                  java.util.List.of(),
                  null,
                  ADMIN));
      assertThat(soft.isSuccess()).as(describe(soft)).isTrue();
      givenPublished();

      JsonNode hits =
          body(
              perform(
                  get("/api/v1/skills")
                      .param("q", "skill")
                      .param("lang", "en")
                      .param("type", "SOFT")));

      assertThat(hits).hasSize(1);
      assertThat(hits.get(0).path("code").asText()).isEqualTo("REST-SOFT");
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"/api/v1/skills", "/api/v1/occupations", "/api/v1/training-programs"})
    @DisplayName(
        "AC-BC02-02 Q-BC02-T02 a search with q blank after trim answers 400 TAXONOMY_INVALID_QUERY")
    void blankQuery(String path) throws Exception {
      assertProblem(
          perform(get(path).param("q", "   ").param("lang", "en")), 400, "TAXONOMY_INVALID_QUERY");
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"/api/v1/skills", "/api/v1/occupations", "/api/v1/training-programs"})
    @DisplayName(
        "AC-BC02-02 Q-BC02-T02 a search with q longer than 100 characters answers 400 TAXONOMY_INVALID_QUERY, 100 characters answer 200")
    void longQuery(String path) throws Exception {
      assertProblem(
          perform(get(path).param("q", "a".repeat(101)).param("lang", "en")),
          400,
          "TAXONOMY_INVALID_QUERY");
      assertThat(perform(get(path).param("q", "a".repeat(100)).param("lang", "en")).getStatus())
          .isEqualTo(200);
    }

    @Test
    @DisplayName(
        "AC-BC02-16 AC-BC02-18 GET /reference-lists/GOVERNORATE answers the 16 governorates with key, ordered and region")
    void governorates() throws Exception {
      MockHttpServletResponse response = perform(get("/api/v1/reference-lists/GOVERNORATE"));

      assertThat(response.getStatus()).isEqualTo(200);
      JsonNode list = body(response);
      assertThat(list.path("key").asText()).isEqualTo("GOVERNORATE");
      assertThat(list.path("ordered").asBoolean()).isFalse();
      assertThat(list.path("items")).hasSize(16);
      list.path("items")
          .forEach(i -> {
            assertThat(i.path("code").asText()).startsWith("PS-");
            assertThat(i.path("labelAr").asText()).isNotBlank();
            assertThat(i.path("labelEn").asText()).isNotBlank();
            assertThat(i.path("order").isInt()).isTrue();
            assertThat(i.path("attributes").path("region").asText()).isIn("WEST_BANK", "GAZA");
            assertThat(i.path("status").asText()).isEqualTo("ACTIVE");
          });
    }

    @Test
    @DisplayName(
        "AC-BC02-13 §12 GET /reference-lists/{unknown} answers 404 TAXONOMY_REFERENCE_LIST_NOT_FOUND")
    void unknownReferenceList() throws Exception {
      assertProblem(
          perform(get("/api/v1/reference-lists/NO_SUCH_LIST")),
          404,
          "TAXONOMY_REFERENCE_LIST_NOT_FOUND");
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(
        strings = {
          "/api/v1/skills/NOPE-1",
          "/api/v1/occupations/NOPE-1",
          "/api/v1/training-programs/NOPE-1"
        })
    @DisplayName("AC-BC02-04 §12 GET of an unknown item answers 404 TAXONOMY_ITEM_NOT_FOUND")
    void unknownItem(String path) throws Exception {
      assertProblem(perform(get(path)), 404, "TAXONOMY_ITEM_NOT_FOUND");
    }

    @Test
    @DisplayName(
        "AC-BC02-14 GET /taxonomy-releases/{unknown} answers 404 TAXONOMY_RELEASE_NOT_FOUND")
    void unknownRelease() throws Exception {
      assertProblem(
          perform(get("/api/v1/taxonomy-releases/99")), 404, "TAXONOMY_RELEASE_NOT_FOUND");
    }

    @Test
    @DisplayName(
        "AC-BC02-14 GET /taxonomy-releases pages releases as {items, page, size, totalItems}")
    void listReleases() throws Exception {
      givenReleaseWithSkill("REST-L1");

      JsonNode page = body(perform(get("/api/v1/taxonomy-releases?page=0&size=20")));

      assertThat(page.path("totalItems").asLong()).isEqualTo(2);
      assertThat(page.path("page").asInt()).isZero();
      assertThat(page.path("size").asInt()).isEqualTo(20);
      assertThat(page.path("items")).hasSize(2);
    }

    @Test
    @DisplayName(
        "AC-BC02-02 GET /skills?q&lang searches by label and answers both labels; GET /skills/{code} the skill")
    void searchAndLookup() throws Exception {
      givenProposedSkill("REST-WELD", "لحام", "Welding", en("arc welding"));
      givenPublished();

      JsonNode hits = body(perform(get("/api/v1/skills").param("q", "لحام").param("lang", "ar")));
      JsonNode skill = body(perform(get("/api/v1/skills/REST-WELD")));

      assertThat(hits).anySatisfy(h -> assertThat(h.path("code").asText()).isEqualTo("REST-WELD"));
      assertThat(skill.path("labelAr").asText()).isEqualTo("لحام");
      assertThat(skill.path("labelEn").asText()).isEqualTo("Welding");
      assertThat(skill.path("status").asText()).isEqualTo("ACTIVE");
      assertThat(skill.path("skillType").asText()).isEqualTo("HARD");
    }
  }

  @Nested
  class Proposals {

    @Test
    @DisplayName("AC-BC02-01 POST skill with an invalid code answers 400 TAXONOMY_INVALID_CODE")
    void invalidCode() throws Exception {
      assertProblem(
          postAsAdmin(CHANGE_SET + "/skills", skillJson("bad code!", "لحام", "Welding", null)),
          400,
          "TAXONOMY_INVALID_CODE");
    }

    @Test
    @DisplayName("AC-BC02-01 POST skill without Arabic label answers 400 TAXONOMY_LABEL_REQUIRED")
    void labelRequired() throws Exception {
      assertProblem(
          postAsAdmin(CHANGE_SET + "/skills", skillJson("REST-1", null, "Welding", null)),
          400,
          "TAXONOMY_LABEL_REQUIRED");
    }

    @Test
    @DisplayName(
        "AC-BC02-01 POST skill: 409 TAXONOMY_CHANGE_CONFLICT in the draft, 409 TAXONOMY_CODE_ALREADY_EXISTS once published")
    void conflicts() throws Exception {
      assertThat(
              postAsAdmin(CHANGE_SET + "/skills", skillJson("REST-2", "لحام", "Welding", null))
                  .getStatus())
          .isEqualTo(201);
      assertProblem(
          postAsAdmin(CHANGE_SET + "/skills", skillJson("REST-2", "لحام", "Welding", null)),
          409,
          "TAXONOMY_CHANGE_CONFLICT");
      givenPublished();
      assertProblem(
          postAsAdmin(CHANGE_SET + "/skills", skillJson("REST-2", "لحام", "Welding", null)),
          409,
          "TAXONOMY_CODE_ALREADY_EXISTS");
    }

    @Test
    @DisplayName(
        "AC-BC02-11 POST skill with an active skill's synonym answers 409 TAXONOMY_SYNONYM_CONFLICT")
    void synonymConflict() throws Exception {
      givenProposedSkill("REST-XL", "إكسل", "Spreadsheets", en("excel"));
      givenPublished();

      assertProblem(
          postAsAdmin(CHANGE_SET + "/skills", skillJson("REST-3", "جداول", "Tables", "Excel")),
          409,
          "TAXONOMY_SYNONYM_CONFLICT");
    }

    @Test
    @DisplayName(
        "AC-BC02-12 POST occupation: 422 TAXONOMY_PARENT_NOT_FOUND for a missing parent, 422 TAXONOMY_HIERARCHY_CYCLE for itself as parent")
    void occupationHierarchy() throws Exception {
      assertProblem(
          postAsAdmin(CHANGE_SET + "/occupations", occupationJson("isco:7212", "isco:72")),
          422,
          "TAXONOMY_PARENT_NOT_FOUND");
      assertProblem(
          postAsAdmin(CHANGE_SET + "/occupations", occupationJson("isco:9", "isco:9")),
          422,
          "TAXONOMY_HIERARCHY_CYCLE");
      assertThat(
              postAsAdmin(CHANGE_SET + "/occupations", occupationJson("isco:7", null)).getStatus())
          .isEqualTo(201);
    }

    @Test
    @DisplayName(
        "AC-BC02-16 AC-BC02-13 POST reference item: 422 TAXONOMY_ATTRIBUTE_INVALID without region, 422 TAXONOMY_ORDER_INVALID for a taken order, 409 for a duplicate code")
    void referenceItems() throws Exception {
      assertProblem(
          postAsAdmin(
              CHANGE_SET + "/reference-lists/GOVERNORATE/items",
              referenceItemJson("PS-NEW", 17, "{}")),
          422,
          "TAXONOMY_ATTRIBUTE_INVALID");
      assertProblem(
          postAsAdmin(
              CHANGE_SET + "/reference-lists/LANGUAGE_LEVEL/items",
              referenceItemJson("C2", 3, "{}")),
          422,
          "TAXONOMY_ORDER_INVALID");
      assertProblem(
          postAsAdmin(
              CHANGE_SET + "/reference-lists/LANGUAGE_LEVEL/items",
              referenceItemJson("FLUENT", 9, "{}")),
          409,
          "TAXONOMY_CODE_ALREADY_EXISTS");
      assertThat(
              postAsAdmin(
                      CHANGE_SET + "/reference-lists/NO_SUCH_LIST/items",
                      referenceItemJson("X", 1, "{}"))
                  .getStatus())
          .isEqualTo(404);
    }

    @Test
    @DisplayName(
        "AC-BC02-03 POST rename / retirement / reference-item-change of unknown items answer 404 TAXONOMY_ITEM_NOT_FOUND")
    void unknownItems() throws Exception {
      assertProblem(
          postAsAdmin(
              CHANGE_SET + "/renames",
              "{\"itemType\":\"SKILL\",\"code\":\"NOPE\",\"labelAr\":\"أ\",\"labelEn\":\"A\"}"),
          404,
          "TAXONOMY_ITEM_NOT_FOUND");
      assertProblem(
          postAsAdmin(
              CHANGE_SET + "/retirements",
              "{\"itemType\":\"SKILL\",\"code\":\"NOPE\",\"replacedBy\":null}"),
          404,
          "TAXONOMY_ITEM_NOT_FOUND");
      assertProblem(
          postAsAdmin(
              CHANGE_SET + "/reference-item-changes",
              "{\"listKey\":\"GOVERNORATE\",\"code\":\"PS-NOPE\",\"order\":30,\"attributes\":null}"),
          404,
          "TAXONOMY_ITEM_NOT_FOUND");
      assertProblem(
          postAsAdmin(
              CHANGE_SET + "/synonym-changes",
              "{\"skillCode\":\"NOPE\",\"synonyms\":[{\"language\":\"EN\",\"term\":\"x\"}]}"),
          404,
          "TAXONOMY_ITEM_NOT_FOUND");
    }

    @Test
    @DisplayName(
        "AC-BC02-03 POST retirement: 409 TAXONOMY_ITEM_ALREADY_RETIRED for a retired item, 422 TAXONOMY_REPLACEMENT_INVALID for itself as replacement")
    void retirementErrors() throws Exception {
      givenReleaseWithSkill("REST-R1");
      assertProblem(
          postAsAdmin(
              CHANGE_SET + "/retirements",
              "{\"itemType\":\"SKILL\",\"code\":\"REST-R1\",\"replacedBy\":\"REST-R1\"}"),
          422,
          "TAXONOMY_REPLACEMENT_INVALID");
      assertThat(
              postAsAdmin(
                      CHANGE_SET + "/retirements",
                      "{\"itemType\":\"SKILL\",\"code\":\"REST-R1\",\"replacedBy\":null}")
                  .getStatus())
          .isEqualTo(201);
      givenPublished();

      assertProblem(
          postAsAdmin(
              CHANGE_SET + "/retirements",
              "{\"itemType\":\"SKILL\",\"code\":\"REST-R1\",\"replacedBy\":null}"),
          409,
          "TAXONOMY_ITEM_ALREADY_RETIRED");
    }

    @Test
    @DisplayName(
        "AC-BC02-03 DELETE /proposals/{id} answers 204 for a proposal and 404 TAXONOMY_PROPOSAL_NOT_FOUND afterwards")
    void withdraw() throws Exception {
      UUID id = givenProposedSkill("REST-W", "لحام", "Welding").value();

      assertThat(asAdmin(delete(CHANGE_SET + "/proposals/" + id)).getStatus()).isEqualTo(204);
      assertProblem(
          asAdmin(delete(CHANGE_SET + "/proposals/" + id)), 404, "TAXONOMY_PROPOSAL_NOT_FOUND");
    }

    @Test
    @DisplayName(
        "AC-BC02-07 GET /taxonomy-change-sets/current answers the proposals with proposer and time")
    void currentChangeSet() throws Exception {
      UUID id = givenProposedSkill("REST-CS", "لحام", "Welding").value();

      JsonNode cs = body(asAdmin(get(CHANGE_SET)));

      assertThat(cs.path("changeSetId").asText()).isNotBlank();
      JsonNode p = cs.path("proposals").get(0);
      assertThat(p.path("proposalId").asText()).isEqualTo(id.toString());
      assertThat(p.path("itemType").asText()).isEqualTo("SKILL");
      assertThat(p.path("code").asText()).isEqualTo("REST-CS");
      assertThat(p.path("changeType").asText()).isEqualTo("ADDED");
      assertThat(p.path("proposedBy").asText()).isEqualTo(ADMIN.userAccountId().value().toString());
      assertThat(p.path("proposedAt").asText()).endsWith("Z");
    }
  }

  @Nested
  class Releases {

    @Test
    @DisplayName(
        "AC-BC02-11 §12 POST /taxonomy-releases answers 422 TAXONOMY_SYNONYM_CONFLICT when the publish re-check fails")
    void publishRecheckIs422() throws Exception {
      givenProposedSkill("REST-OTHER", "جداول", "Tables", en("tabulator"));
      givenPublished();
      givenProposedSkill("REST-S", "إكسل", "Spreadsheets", en("excel"));
      assertThat(
              jdbc.sql(
                      "UPDATE taxonomy.skill_synonym SET term = 'excel', normalized_term = 'excel'"
                          + " WHERE skill_code = 'REST-OTHER'")
                  .update())
          .isOne();

      assertProblem(asAdmin(post("/api/v1/taxonomy-releases")), 422, "TAXONOMY_SYNONYM_CONFLICT");
      assertThat(count("SELECT count(*) FROM taxonomy.taxonomy_release WHERE version > 2"))
          .isZero();
    }

    @Test
    @DisplayName(
        "AC-BC02-06 POST /taxonomy-releases with nothing proposed answers 409 TAXONOMY_CHANGE_SET_EMPTY")
    void emptyRelease() throws Exception {
      assertProblem(asAdmin(post("/api/v1/taxonomy-releases")), 409, "TAXONOMY_CHANGE_SET_EMPTY");
    }

    @Test
    @DisplayName(
        "AC-BC02-05 POST /taxonomy-releases answers 201 TaxonomyReleaseResponse(version, publishedAt, changes)")
    void publishRelease() throws Exception {
      givenProposedSkill("REST-P", "لحام", "Welding");

      MockHttpServletResponse response = asAdmin(post("/api/v1/taxonomy-releases"));

      assertThat(response.getStatus()).as(response.getContentAsString()).isEqualTo(201);
      JsonNode release = body(response);
      assertThat(release.path("version").asLong()).isEqualTo(2);
      assertThat(release.path("publishedAt").asText()).endsWith("Z");
      assertThat(release.path("changes")).hasSize(1);
      assertThat(release.path("changes").get(0).path("code").asText()).isEqualTo("REST-P");
      assertThat(reader.findSkill(new SkillCode("REST-P"))).isPresent();
    }
  }

  @Nested
  class NoDelete {

    @ParameterizedTest(name = "DELETE {0}")
    @ValueSource(
        strings = {
          "/api/v1/skills/REST-D",
          "/api/v1/occupations/REST-D",
          "/api/v1/training-programs/REST-D",
          "/api/v1/reference-lists/GOVERNORATE",
          "/api/v1/taxonomy-releases/1"
        })
    @DisplayName(
        "AC-BC02-03 AC-BC02-06 there is no DELETE route for items, lists or releases (404/405)")
    void noDeleteRoute(String path) throws Exception {
      givenReleaseWithSkill("REST-D");

      assertThat(asAdmin(delete(path)).getStatus()).isIn(404, 405);
      assertThat(reader.findSkill(new SkillCode("REST-D"))).isPresent();
      assertThat(count("SELECT count(*) FROM taxonomy.taxonomy_release WHERE version = 1")).isOne();
    }
  }
}
