package org.jobsite.taxonomy.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.taxonomy.application.command.ProposeAddReferenceItemCommand;
import org.jobsite.taxonomy.application.command.ProposeRetireCommand;
import org.jobsite.taxonomy.contracts.api.ReferenceListKey;
import org.jobsite.taxonomy.contracts.events.TaxonomyItemType;
import org.jobsite.taxonomy.domain.model.ProposedChangeId;
import org.jobsite.taxonomy.integration.support.TaxonomyIntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;

/**
 * T-BC02-I14 (G-W1-BC02-RETIRED, G-W1-BC02-REPLACEDBY; AC-BC02-20, AC-BC02-21): over MockMvc with
 * the real security chain (ADMIN, MFA), changes to RETIRED items answer 409 {@code
 * TAXONOMY_ITEM_ALREADY_RETIRED} and a reference-item retire with {@code replacedBy} answers 422
 * {@code TAXONOMY_REPLACEMENT_INVALID}; problem+json carries {@code code} and {@code
 * correlationId}; no proposal is stored.
 */
class RetiredItemRestIT extends TaxonomyIntegrationTest {

  private static final String CHANGE_SET = "/api/v1/taxonomy-change-sets/current";
  private static final ReferenceListKey EDU = ReferenceListKey.EDUCATION_LEVEL;

  @Autowired ObjectMapper objectMapper;

  @BeforeEach
  void fresh() {
    resetToBaseline();
  }

  private MockHttpServletResponse postAsAdmin(String path, String json) throws Exception {
    return mvc.perform(
            post(path)
                .header(STUB_HEADER, ADMIN_HEADER)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json))
        .andReturn()
        .getResponse();
  }

  private void assertProblem(MockHttpServletResponse response, int status, String code)
      throws Exception {
    assertThat(response.getStatus()).as(response.getContentAsString()).isEqualTo(status);
    assertThat(response.getContentType()).startsWith("application/problem+json");
    JsonNode body = objectMapper.readTree(response.getContentAsByteArray());
    assertThat(body.path("code").asText()).isEqualTo(code);
    assertThat(UUID.fromString(body.path("correlationId").asText())).isNotNull();
  }

  private void seed(Result<ProposedChangeId> r) {
    assertThat(r.isSuccess()).as("seed -> %s", describe(r)).isTrue();
  }

  private long openProposals() {
    return count(
        "SELECT count(*) FROM taxonomy.proposed_change p JOIN taxonomy.taxonomy_change_set c"
            + " ON c.change_set_id = p.change_set_id WHERE c.status = 'OPEN'");
  }

  /** Release 2 adds S9, DIPLOMA, BACHELOR, MASTER; release 3 retires S9 and DIPLOMA. */
  private void givenRetiredSkillAndDiploma() {
    givenProposedSkill("I14-S9", "لحام", "Welding", en("weld"));
    for (String[] item :
        new String[][] {
          {"DIPLOMA", "دبلوم", "Diploma", "1"},
          {"BACHELOR", "بكالوريوس", "Bachelor", "2"},
          {"MASTER", "ماجستير", "Master", "3"}
        }) {
      seed(
          commandBus.send(
              new ProposeAddReferenceItemCommand(
                  EDU, item[0], item[1], item[2], Integer.parseInt(item[3]), Map.of(), ADMIN)));
    }
    givenPublished();
    seed(commandBus.send(new ProposeRetireCommand(TaxonomyItemType.SKILL, "I14-S9", null, ADMIN)));
    seed(
        commandBus.send(
            new ProposeRetireCommand(
                TaxonomyItemType.REFERENCE_ITEM, "EDUCATION_LEVEL:DIPLOMA", null, ADMIN)));
    givenPublished();
  }

  @Test
  @DisplayName(
      "T-BC02-I14 AC-BC02-20 POST renames / synonym-changes / reference-item-changes of a RETIRED item answer 409 TAXONOMY_ITEM_ALREADY_RETIRED; no proposal stored")
  void retiredItemChangesAre409() throws Exception {
    givenRetiredSkillAndDiploma();

    assertProblem(
        postAsAdmin(
            CHANGE_SET + "/renames",
            "{\"itemType\":\"SKILL\",\"code\":\"I14-S9\",\"labelAr\":\"لحام جديد\","
                + "\"labelEn\":\"New welding\"}"),
        409,
        "TAXONOMY_ITEM_ALREADY_RETIRED");
    assertProblem(
        postAsAdmin(
            CHANGE_SET + "/synonym-changes",
            "{\"skillCode\":\"I14-S9\",\"synonyms\":[{\"language\":\"EN\",\"term\":\"welding work\"}]}"),
        409,
        "TAXONOMY_ITEM_ALREADY_RETIRED");
    assertProblem(
        postAsAdmin(
            CHANGE_SET + "/reference-item-changes",
            "{\"listKey\":\"EDUCATION_LEVEL\",\"code\":\"DIPLOMA\",\"order\":9,\"attributes\":null}"),
        409,
        "TAXONOMY_ITEM_ALREADY_RETIRED");

    assertThat(openProposals()).isZero();
  }

  @Test
  @DisplayName(
      "T-BC02-I14 AC-BC02-21 POST retirements {REFERENCE_ITEM, EDUCATION_LEVEL:BACHELOR, replacedBy MASTER} answers 422 TAXONOMY_REPLACEMENT_INVALID; no proposal stored; without replacedBy it answers 201")
  void referenceRetireWithReplacementIs422() throws Exception {
    givenRetiredSkillAndDiploma();

    assertProblem(
        postAsAdmin(
            CHANGE_SET + "/retirements",
            "{\"itemType\":\"REFERENCE_ITEM\",\"code\":\"EDUCATION_LEVEL:BACHELOR\","
                + "\"replacedBy\":\"MASTER\"}"),
        422,
        "TAXONOMY_REPLACEMENT_INVALID");
    assertThat(openProposals()).isZero();

    MockHttpServletResponse ok =
        postAsAdmin(
            CHANGE_SET + "/retirements",
            "{\"itemType\":\"REFERENCE_ITEM\",\"code\":\"EDUCATION_LEVEL:BACHELOR\","
                + "\"replacedBy\":null}");
    assertThat(ok.getStatus()).as(ok.getContentAsString()).isEqualTo(201);
    assertThat(openProposals()).isEqualTo(1);
  }
}
