package org.jobsite.taxonomy.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;
import org.jobsite.buildingblocks.sharedkernel.TaxonomyVersion;
import org.jobsite.taxonomy.contracts.events.TaxonomyUpdated;
import org.jobsite.taxonomy.integration.support.TaxonomyIntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MvcResult;

/** Slice S5 (per plan) — TaxonomyVersion on the wire is a JSON number (CX-02; AC-15). */
class WireFormatIT extends TaxonomyIntegrationTest {

  @Autowired ObjectMapper objectMapper;

  @BeforeEach
  void fresh() {
    resetToBaseline();
  }

  private JsonNode getJson(String path) throws Exception {
    MvcResult result = mvc.perform(get(path)).andReturn();
    assertThat(result.getResponse().getStatus()).as("GET %s", path).isEqualTo(200);
    return objectMapper.readTree(result.getResponse().getContentAsByteArray());
  }

  @Test
  @DisplayName(
      "T-BC02-I13 AC-BC02-15 the outbox payload of release 5 has \"taxonomyVersion\":5 as a JSON number")
  void outboxPayloadNumber() {
    givenReleaseWithSkill("I13-2");
    givenReleaseWithSkill("I13-3");
    givenReleaseWithSkill("I13-4");
    long highWater = outboxHighWater();

    assertThat(givenReleaseWithSkill("I13-5")).isEqualTo(new TaxonomyVersion(5));

    assertThat(taxonomyUpdatedSince(highWater))
        .singleElement()
        .satisfies((Map<String, Object> row) -> {
          assertThat(row.get("version_json_type")).isEqualTo("number");
          assertThat(row.get("taxonomy_version")).isEqualTo(5L);
          assertThat((String) row.get("payload")).contains("\"taxonomyVersion\": 5");
        });
  }

  @Test
  @DisplayName(
      "T-BC02-I13 AC-BC02-15 REST SkillResponse.lastChangedInVersion and TaxonomyReleaseResponse.version are JSON numbers")
  void restNumbers() throws Exception {
    givenReleaseWithSkill("I13-2");
    givenReleaseWithSkill("I13-3");
    givenReleaseWithSkill("I13-4");
    givenReleaseWithSkill("I13-5");

    JsonNode skill = getJson("/api/v1/skills/I13-5");
    JsonNode release = getJson("/api/v1/taxonomy-releases/5");
    JsonNode current = getJson("/api/v1/taxonomy-releases/current");

    assertThat(skill.get("lastChangedInVersion").isNumber()).isTrue();
    assertThat(skill.get("lastChangedInVersion").asLong()).isEqualTo(5L);
    assertThat(release.get("version").isNumber()).isTrue();
    assertThat(release.get("version").asLong()).isEqualTo(5L);
    assertThat(current.get("version").asLong()).isEqualTo(5L);
    assertThat(release.get("changes").get(0).get("itemType").asText()).isEqualTo("SKILL");
    assertThat(release.get("changes").get(0).get("code").asText()).isEqualTo("I13-5");
    assertThat(release.get("changes").get(0).get("changeType").asText()).isEqualTo("ADDED");
  }

  @Test
  @DisplayName(
      "T-BC02-I13 AC-BC02-15 deserialising {\"taxonomyVersion\":0} fails the K-12 validation")
  void zeroVersionRejected() {
    assertThatThrownBy(() ->
            objectMapper.readValue("{\"taxonomyVersion\":0,\"changes\":[]}", TaxonomyUpdated.class))
        .isInstanceOf(Exception.class);
    assertThat(
            assertDoesNotThrow(() ->
                objectMapper.readValue(
                    "{\"taxonomyVersion\":5,\"changes\":[]}", TaxonomyUpdated.class)))
        .extracting(TaxonomyUpdated::taxonomyVersion)
        .isEqualTo(new TaxonomyVersion(5));
  }

  private static <T> T assertDoesNotThrow(java.util.concurrent.Callable<T> call) {
    try {
      return call.call();
    } catch (Exception e) {
      throw new AssertionError("unexpected exception", e);
    }
  }
}
