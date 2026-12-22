package org.jobsite.matching.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.matching.acceptance.support.MatchingHarness.ADMIN;
import static org.jobsite.matching.acceptance.support.MatchingHarness.ON_WEIGHTS_CHANGED;
import static org.jobsite.matching.acceptance.support.ResultAssertions.assertFailure;
import static org.jobsite.matching.acceptance.support.ResultAssertions.assertSuccess;

import java.math.BigDecimal;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.jobsite.buildingblocks.domain.ErrorKind;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.matching.acceptance.support.Fixtures;
import org.jobsite.matching.acceptance.support.MatchingHarness;
import org.jobsite.matching.application.command.AdjustMatchingPolicy;
import org.jobsite.matching.application.command.RollBackMatchingPolicy;
import org.jobsite.matching.application.query.GetMatchingPolicy;
import org.jobsite.matching.application.query.GetMatchingPolicyHistory;
import org.jobsite.matching.contracts.api.MatchingPolicyView;
import org.jobsite.matching.contracts.events.MatchGenerated;
import org.jobsite.matching.contracts.events.MatchingWeightsChanged;
import org.jobsite.matching.domain.model.MatchState;
import org.jobsite.matching.domain.model.MatchingCriterion;
import org.jobsite.matching.domain.model.PolicyStatus;
import org.jobsite.matching.domain.model.PolicyVersion;
import org.jobsite.matching.domain.model.PolicyVersionNumber;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** Slice S1 (policy, #18) and the policy half of S2 (A17): AC-BC11-35, 36, 37, 38, 44. */
@Tag("BC-11")
class MatchingPolicyAcceptanceTest {

  private static final Map<MatchingCriterion, BigDecimal> W2 =
      weights("0.30", "0.20", "0.10", "0.15", "0.15", "0.10");

  /** SKILLS, EDUCATION, TRAINING, LOCATION, EXPERIENCE, SALARY. */
  private static Map<MatchingCriterion, BigDecimal> weights(
      String skills,
      String education,
      String training,
      String location,
      String experience,
      String salary) {
    Map<MatchingCriterion, BigDecimal> m = new EnumMap<>(MatchingCriterion.class);
    m.put(MatchingCriterion.SKILLS, new BigDecimal(skills));
    m.put(MatchingCriterion.EDUCATION, new BigDecimal(education));
    m.put(MatchingCriterion.TRAINING, new BigDecimal(training));
    m.put(MatchingCriterion.LOCATION, new BigDecimal(location));
    m.put(MatchingCriterion.EXPERIENCE, new BigDecimal(experience));
    m.put(MatchingCriterion.SALARY, new BigDecimal(salary));
    return m;
  }

  /** Six weights whose sum is {@code sum} (the rest of the mass goes to SKILLS). */
  private static Map<MatchingCriterion, BigDecimal> weightsSumming(String sum) {
    BigDecimal skills = new BigDecimal(sum).subtract(new BigDecimal("0.60"));
    return weights(skills.toPlainString(), "0.15", "0.05", "0.10", "0.20", "0.10");
  }

  private static Result<PolicyVersionNumber> adjust(
      MatchingHarness h, Map<MatchingCriterion, BigDecimal> w, int threshold, String reason) {
    return h.bus.send(new AdjustMatchingPolicy(w, threshold, reason, ADMIN));
  }

  private static int activeVersion(MatchingHarness h) {
    return h.policies.load().activeVersion().number().value();
  }

  @Test
  @DisplayName(
      "T-BC11-A18 AC-BC11-36 weights that do not sum to exactly 1.0000 (0.95, 0.9999, 1.0001) or hold a negative weight are MATCHING_INVALID_WEIGHTS: no #18, policy unchanged; 1.0000 is accepted")
  void invalidWeights() {
    MatchingHarness h = new MatchingHarness();

    for (String sum : List.of("0.95", "0.9999", "1.0001")) {
      Result<PolicyVersionNumber> r = adjust(h, weightsSumming(sum), 60, "tune");
      assertFailure(r, "MATCHING_INVALID_WEIGHTS", ErrorKind.VALIDATION);
    }
    Map<MatchingCriterion, BigDecimal> negative =
        weights("1.10", "-0.10", "0.00", "0.00", "0.00", "0.00");
    assertFailure(
        adjust(h, negative, 60, "tune"), "MATCHING_INVALID_WEIGHTS", ErrorKind.VALIDATION);
    Map<MatchingCriterion, BigDecimal> five = new EnumMap<>(weightsSumming("1.0000"));
    five.remove(MatchingCriterion.SALARY);
    assertFailure(adjust(h, five, 60, "tune"), "MATCHING_INVALID_WEIGHTS", ErrorKind.VALIDATION);

    assertThat(h.published(MatchingWeightsChanged.class)).isEmpty();
    assertThat(activeVersion(h)).isEqualTo(1);
    assertThat(h.policies.load().versions()).hasSize(1);

    assertSuccess(adjust(h, weightsSumming("1.0000"), 60, "tune"));
    assertThat(activeVersion(h)).isEqualTo(2);
  }

  @Test
  @DisplayName(
      "T-BC11-A18 AC-BC11-35 threshold -1 and 101 are MATCHING_INVALID_THRESHOLD; 0 and 100 are accepted; a blank reason is MATCHING_REASON_REQUIRED; nothing is published for a failure")
  void invalidThresholdAndReason() {
    MatchingHarness h = new MatchingHarness();
    Map<MatchingCriterion, BigDecimal> w = weightsSumming("1.0000");

    assertFailure(adjust(h, w, -1, "tune"), "MATCHING_INVALID_THRESHOLD", ErrorKind.VALIDATION);
    assertFailure(adjust(h, w, 101, "tune"), "MATCHING_INVALID_THRESHOLD", ErrorKind.VALIDATION);
    assertFailure(adjust(h, w, 60, ""), "MATCHING_REASON_REQUIRED", ErrorKind.VALIDATION);
    assertFailure(adjust(h, w, 60, "   "), "MATCHING_REASON_REQUIRED", ErrorKind.VALIDATION);
    assertFailure(adjust(h, w, 60, null), "MATCHING_REASON_REQUIRED", ErrorKind.VALIDATION);
    assertThat(h.published(MatchingWeightsChanged.class)).isEmpty();
    assertThat(activeVersion(h)).isEqualTo(1);

    assertThat(assertSuccess(adjust(h, w, 0, "lowest")).value()).isEqualTo(2);
    assertThat(assertSuccess(adjust(h, w, 100, "highest")).value()).isEqualTo(3);
    assertThat(h.policies.load().activeVersion().threshold().value()).isEqualTo(100);
  }

  @Test
  @DisplayName(
      "T-BC11-A17 AC-BC11-35 AC-BC11-37 AC-BC11-38 a valid adjustment makes version 2 active (v1 superseded, shortlist size kept) and publishes #18 with the six v1 fields (aggregate id PLATFORM, rolledBackFromVersion null)")
  void adjustPublishesTheChange() {
    MatchingHarness h = new MatchingHarness();

    Result<PolicyVersionNumber> r = adjust(h, W2, 70, "raise the bar");

    assertThat(assertSuccess(r).value()).isEqualTo(2);
    List<PolicyVersion> versions = h.policies.load().versions();
    assertThat(versions).extracting(v -> v.number().value()).containsExactly(1, 2);
    assertThat(versions.get(0).status()).isEqualTo(PolicyStatus.SUPERSEDED);
    assertThat(versions.get(1).status()).isEqualTo(PolicyStatus.ACTIVE);
    assertThat(h.policies.load().activeVersion().shortlistSize().value()).isEqualTo(100);
    assertThat(h.policies.load().activeVersion().threshold().value()).isEqualTo(70);
    assertThat(h.policies.load().activeVersion().changedBy()).isEqualTo(ADMIN);
    assertThat(h.policies.load().activeVersion().reason()).isEqualTo("raise the bar");

    List<MatchingWeightsChanged> events = h.published(MatchingWeightsChanged.class);
    assertThat(events).hasSize(1);
    MatchingWeightsChanged e = events.get(0);
    assertThat(e.weightsVersion()).isEqualTo(2);
    assertThat(e.threshold()).isEqualTo(70);
    assertThat(e.changedBy()).isEqualTo(ADMIN);
    assertThat(e.reason()).isEqualTo("raise the bar");
    assertThat(e.rolledBackFromVersion()).isNull();
    assertThat(e.aggregateId()).isEqualTo("PLATFORM");
    assertThat(e.weights().keySet())
        .containsExactlyInAnyOrder(
            "SKILLS", "EDUCATION", "TRAINING", "LOCATION", "EXPERIENCE", "SALARY");
    assertThat(e.weights().get("SKILLS")).isEqualByComparingTo("0.30");
    assertThat(e.weights().get("SALARY")).isEqualByComparingTo("0.10");
  }

  @Test
  @DisplayName(
      "T-BC11-A17 AC-BC11-37 the own #18 handler enqueues one ALL task; after the worker every match carries policy version 2 and a match below the new threshold is BELOW_THRESHOLD without a #14")
  void policyChangeReRanksEverything() {
    MatchingHarness h = new MatchingHarness();
    JobSeekerId s = h.newSeeker();
    JobPostingId j65 = h.newJob();
    JobPostingId j80 = h.newJob();
    var employer = h.newEmployer();
    h.job(j65, employer, Fixtures.job().scoring(65).build());
    h.job(j80, employer, Fixtures.job().scoring(80).build());
    h.seeker(s, Fixtures.centurion());
    h.settle();
    assertThat(h.match(s, j65).state()).isEqualTo(MatchState.ABOVE_THRESHOLD);
    assertThat(h.match(s, j65).computedWith().policyVersion().value()).isEqualTo(1);
    int generatedBefore = h.published(MatchGenerated.class).size();

    assertSuccess(adjust(h, weightsSumming("1.0000"), 70, "raise the bar"));
    MatchingWeightsChanged changed = h.published(MatchingWeightsChanged.class).get(0);
    h.deliverOk(ON_WEIGHTS_CHANGED, h.envelopes.envelope(changed));

    assertThat(h.tasks.pending(org.jobsite.matching.domain.model.TaskType.ALL)).hasSize(1);
    h.settle();

    assertThat(h.match(s, j65).computedWith().policyVersion().value()).isEqualTo(2);
    assertThat(h.match(s, j80).computedWith().policyVersion().value()).isEqualTo(2);
    assertThat(h.match(s, j65).state()).isEqualTo(MatchState.BELOW_THRESHOLD);
    assertThat(h.match(s, j80).state()).isEqualTo(MatchState.ABOVE_THRESHOLD);
    assertThat(h.match(s, j65).score().overall()).isEqualTo(65);
    assertThat(h.published(MatchGenerated.class)).hasSize(generatedBefore);
  }

  @Test
  @DisplayName(
      "T-BC11-A20 AC-BC11-38 rollback to version 1 makes version 3 with the values of version 1 and rolledBackFrom 1, history untouched, #18 carries rolledBackFromVersion 1")
  void rollBackCreatesANewVersion() {
    MatchingHarness h = new MatchingHarness();
    assertSuccess(adjust(h, W2, 70, "raise the bar"));

    Result<PolicyVersionNumber> r = h.bus.send(new RollBackMatchingPolicy(1, "revert", ADMIN));

    assertThat(assertSuccess(r).value()).isEqualTo(3);
    List<PolicyVersion> versions = h.policies.load().versions();
    assertThat(versions).extracting(v -> v.number().value()).containsExactly(1, 2, 3);
    assertThat(versions)
        .extracting(PolicyVersion::status)
        .containsExactly(PolicyStatus.SUPERSEDED, PolicyStatus.SUPERSEDED, PolicyStatus.ACTIVE);
    PolicyVersion v3 = versions.get(2);
    assertThat(v3.threshold().value()).isEqualTo(60);
    assertThat(v3.weights().weightOf(MatchingCriterion.SKILLS)).isEqualByComparingTo("0.40");
    assertThat(v3.rolledBackFrom().value()).isEqualTo(1);
    assertThat(versions.get(1).threshold().value()).isEqualTo(70);

    List<MatchingWeightsChanged> events = h.published(MatchingWeightsChanged.class);
    assertThat(events).hasSize(2);
    assertThat(events.get(1).weightsVersion()).isEqualTo(3);
    assertThat(events.get(1).rolledBackFromVersion()).isEqualTo(1);
    assertThat(events.get(1).threshold()).isEqualTo(60);
  }

  @Test
  @DisplayName(
      "T-BC11-A20 rollback errors: the active version is MATCHING_ROLLBACK_TARGET_ACTIVE (conflict), an unknown version MATCHING_POLICY_VERSION_NOT_FOUND (not found), a blank reason MATCHING_REASON_REQUIRED; no #18 for any of them")
  void rollBackErrors() {
    MatchingHarness h = new MatchingHarness();
    assertSuccess(adjust(h, W2, 70, "raise the bar"));
    int before = h.published(MatchingWeightsChanged.class).size();

    assertFailure(
        h.bus.send(new RollBackMatchingPolicy(2, "x", ADMIN)),
        "MATCHING_ROLLBACK_TARGET_ACTIVE",
        ErrorKind.CONFLICT);
    assertFailure(
        h.bus.send(new RollBackMatchingPolicy(9, "x", ADMIN)),
        "MATCHING_POLICY_VERSION_NOT_FOUND",
        ErrorKind.NOT_FOUND);
    assertFailure(
        h.bus.send(new RollBackMatchingPolicy(1, " ", ADMIN)),
        "MATCHING_REASON_REQUIRED",
        ErrorKind.VALIDATION);

    assertThat(h.published(MatchingWeightsChanged.class)).hasSize(before);
    assertThat(activeVersion(h)).isEqualTo(2);
  }

  @Test
  @DisplayName(
      "T-BC11-A37 AC-BC11-44 the seed policy is version 1, ACTIVE: SKILLS 0.40, EXPERIENCE 0.20, EDUCATION 0.15, LOCATION 0.10, SALARY 0.10, TRAINING 0.05, threshold 60, shortlist size 100, reason 'initial policy', no changedBy")
  void seedPolicy() {
    MatchingHarness h = new MatchingHarness();

    MatchingPolicyView v = assertSuccess(h.bus.ask(new GetMatchingPolicy()));

    assertThat(v.version()).isEqualTo(1);
    assertThat(v.status()).isEqualTo("ACTIVE");
    assertThat(v.weights().keySet())
        .containsExactlyInAnyOrder(
            "SKILLS", "EXPERIENCE", "EDUCATION", "LOCATION", "SALARY", "TRAINING");
    assertThat(v.weights().get("SKILLS")).isEqualByComparingTo("0.40");
    assertThat(v.weights().get("EXPERIENCE")).isEqualByComparingTo("0.20");
    assertThat(v.weights().get("EDUCATION")).isEqualByComparingTo("0.15");
    assertThat(v.weights().get("LOCATION")).isEqualByComparingTo("0.10");
    assertThat(v.weights().get("SALARY")).isEqualByComparingTo("0.10");
    assertThat(v.weights().get("TRAINING")).isEqualByComparingTo("0.05");
    assertThat(v.threshold()).isEqualTo(60);
    assertThat(v.shortlistSize()).isEqualTo(100);
    assertThat(v.reason()).isEqualTo("initial policy");
    assertThat(v.changedBy()).isNull();
    assertThat(v.rolledBackFromVersion()).isNull();
  }

  @Test
  @DisplayName(
      "T-BC11-A37 AC-BC11-38 the history is newest first and shows who, why and the rollback source of every version")
  void historyIsNewestFirst() {
    MatchingHarness h = new MatchingHarness();
    assertSuccess(adjust(h, W2, 70, "raise the bar"));
    assertSuccess(h.bus.send(new RollBackMatchingPolicy(1, "revert", ADMIN)));

    List<MatchingPolicyView> history = assertSuccess(h.bus.ask(new GetMatchingPolicyHistory()));

    assertThat(history).extracting(MatchingPolicyView::version).containsExactly(3, 2, 1);
    assertThat(history)
        .extracting(MatchingPolicyView::status)
        .containsExactly("ACTIVE", "SUPERSEDED", "SUPERSEDED");
    assertThat(history.get(0).rolledBackFromVersion()).isEqualTo(1);
    assertThat(history.get(0).reason()).isEqualTo("revert");
    assertThat(history.get(0).changedBy()).isEqualTo(ADMIN);
    assertThat(history.get(1).reason()).isEqualTo("raise the bar");
    assertThat(history.get(1).threshold()).isEqualTo(70);
    assertThat(history.get(2).reason()).isEqualTo("initial policy");
    assertThat(history.get(2).changedBy()).isNull();
  }
}
