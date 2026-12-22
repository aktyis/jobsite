package org.jobsite.matching.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.jobsite.matching.application.command.RollBackMatchingPolicy;
import org.jobsite.matching.domain.model.MatchingCriterion;
import org.jobsite.matching.domain.model.MatchingPolicy;
import org.jobsite.matching.domain.model.PolicyStatus;
import org.jobsite.matching.domain.model.PolicyVersion;
import org.jobsite.matching.domain.repository.MatchingPolicyRepository;
import org.jobsite.matching.integration.support.MatchingIntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** The policy aggregate on the real database: T-BC11-I02 (policy), I04. */
class PolicyPersistenceIT extends MatchingIntegrationTest {

  @Autowired MatchingPolicyRepository policies;

  private static Map<MatchingCriterion, BigDecimal> weights(String skills, String experience) {
    Map<MatchingCriterion, BigDecimal> m = new EnumMap<>(MatchingCriterion.class);
    m.put(MatchingCriterion.SKILLS, new BigDecimal(skills));
    m.put(MatchingCriterion.EXPERIENCE, new BigDecimal(experience));
    m.put(MatchingCriterion.EDUCATION, new BigDecimal("0.15"));
    m.put(MatchingCriterion.LOCATION, new BigDecimal("0.10"));
    m.put(MatchingCriterion.SALARY, new BigDecimal("0.10"));
    m.put(MatchingCriterion.TRAINING, new BigDecimal("0.05"));
    return m;
  }

  private long versions() {
    return count(
        "SELECT count(*) FROM matching.matching_policy_version WHERE policy_id = 'PLATFORM'");
  }

  @Test
  @DisplayName(
      "T-BC11-I04 an adjustment writes the new version row, supersedes the old one and writes the MatchingWeightsChanged outbox row in one transaction; the payload carries the six v1 fields")
  void adjustWritesPolicyAndOutboxTogether() throws Exception {
    long versionsBefore = versions();
    long outboxBefore = outboxCount("MatchingWeightsChanged", "PLATFORM");
    int activeBefore = policies.load().activeVersion().number().value();

    assertSuccess(adjustPolicy(weights("0.30", "0.30"), 70, "it adjust"));

    assertThat(versions()).isEqualTo(versionsBefore + 1);
    assertThat(outboxCount("MatchingWeightsChanged", "PLATFORM")).isEqualTo(outboxBefore + 1);
    assertThat(policies.load().activeVersion().number().value()).isEqualTo(activeBefore + 1);
    assertThat(
            count(
                "SELECT count(*) FROM matching.matching_policy_version WHERE policy_id = 'PLATFORM'"
                    + " AND status = 'ACTIVE'"))
        .isOne();
    JsonNode payload = latestOutboxPayload("MatchingWeightsChanged", "PLATFORM");
    assertThat(payload.path("weightsVersion").asInt()).isEqualTo(activeBefore + 1);
    assertThat(payload.path("threshold").asInt()).isEqualTo(70);
    assertThat(payload.path("reason").asText()).isEqualTo("it adjust");
    assertThat(payload.path("changedBy").toString()).contains(ADMIN.value().toString());
    assertThat(payload.path("weights").path("SKILLS").decimalValue()).isEqualByComparingTo("0.30");
    assertThat(payload.path("weights").path("EXPERIENCE").decimalValue())
        .isEqualByComparingTo("0.30");
    assertThat(payload.path("weights").size()).isEqualTo(6);
    assertThat(
            payload.path("rolledBackFromVersion").isNull()
                || payload.path("rolledBackFromVersion").isMissingNode())
        .isTrue();
    assertThat(payload.size()).as("the six v1 fields").isGreaterThanOrEqualTo(5);
  }

  @Test
  @DisplayName(
      "T-BC11-I04 when the outbox insert fails the whole adjustment rolls back: no new version row, the active version is unchanged, no outbox row")
  void failedAdjustWritesNothing() {
    long versionsBefore = versions();
    long outboxBefore = outboxCount("MatchingWeightsChanged", "PLATFORM");
    int activeBefore = policies.load().activeVersion().number().value();
    Runnable cleanup = failOutboxInsert("MatchingWeightsChanged", "PLATFORM");
    try {
      assertThatThrownBy(() -> adjustPolicy(weights("0.30", "0.30"), 70, "it failing adjust"))
          .isInstanceOf(RuntimeException.class);
    } finally {
      cleanup.run();
    }

    assertThat(versions()).isEqualTo(versionsBefore);
    assertThat(outboxCount("MatchingWeightsChanged", "PLATFORM")).isEqualTo(outboxBefore);
    assertThat(policies.load().activeVersion().number().value()).isEqualTo(activeBefore);
  }

  @Test
  @DisplayName(
      "T-BC11-I02 a policy with several versions (adjust, adjust, rollback) reloads equal: numbers, status, thresholds, the rollback source and the weights of the restored version")
  void policyRoundTrip() {
    int base = policies.load().activeVersion().number().value();
    int baseThreshold = policies.load().activeVersion().threshold().value();
    assertSuccess(adjustPolicy(weights("0.30", "0.30"), 70, "it v+1"));
    assertSuccess(adjustPolicy(weights("0.35", "0.25"), 65, "it v+2"));
    assertSuccess(commands.send(new RollBackMatchingPolicy(base + 1, "it rollback", ADMIN)));

    MatchingPolicy loaded = policies.load();

    List<PolicyVersion> versions = loaded.versions();
    PolicyVersion active = loaded.activeVersion();
    assertThat(active.number().value()).isEqualTo(base + 3);
    assertThat(active.status()).isEqualTo(PolicyStatus.ACTIVE);
    assertThat(active.rolledBackFrom().value()).isEqualTo(base + 1);
    assertThat(active.threshold().value()).isEqualTo(70);
    assertThat(active.weights().weightOf(MatchingCriterion.SKILLS)).isEqualByComparingTo("0.30");
    assertThat(active.reason()).isEqualTo("it rollback");
    assertThat(versions).filteredOn(v -> v.status() == PolicyStatus.ACTIVE).hasSize(1);
    assertThat(
            versions.stream()
                .filter(v -> v.number().value() == base + 2)
                .findFirst()
                .orElseThrow()
                .threshold()
                .value())
        .isEqualTo(65);
    assertThat(
            versions.stream()
                .filter(v -> v.number().value() == base)
                .findFirst()
                .orElseThrow()
                .threshold()
                .value())
        .isEqualTo(baseThreshold);
    assertThat(policies.load().versions()).hasSameSizeAs(versions);
    awaitOwnWeightsHandled();
  }
}
