package org.jobsite.matching.domain.model;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.Map;
import org.jobsite.buildingblocks.sharedkernel.AdminId;
import org.jobsite.matching.domain.Fx;
import org.jobsite.matching.domain.event.MatchingPolicyChanged;
import org.jobsite.matching.domain.service.MatchingPolicyFactory;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class PolicyTest {

  private static final AdminId ADMIN = new AdminId(new java.util.UUID(9, 9));

  private static MatchingPolicy seeded() {
    return new MatchingPolicyFactory().seedDefault(Fx.T0);
  }

  @Test
  @DisplayName("T-BC11-U01 weights with five criteria are invalid")
  void fiveWeights() {
    Map<MatchingCriterion, BigDecimal> m = Fx.weightMap("0.4", "0.15", "0.05", "0.1", "0.3", "0");
    m.remove(MatchingCriterion.SALARY);
    assertThat(MatchingWeights.of(m).error().code()).isEqualTo(MatchingErrors.INVALID_WEIGHTS);
    assertThat(MatchingWeights.of(null).error().code()).isEqualTo(MatchingErrors.INVALID_WEIGHTS);
  }

  @Test
  @DisplayName("T-BC11-U02 the weights must sum to exactly 1.0000, each between 0 and 1")
  void sumBoundary() {
    assertThat(
            MatchingWeights.of(Fx.weightMap("0.3999", "0.15", "0.05", "0.1", "0.2", "0.1"))
                .isFailure())
        .isTrue();
    assertThat(
            MatchingWeights.of(Fx.weightMap("0.4", "0.15", "0.05", "0.1", "0.2", "0.1"))
                .isSuccess())
        .isTrue();
    assertThat(
            MatchingWeights.of(Fx.weightMap("0.4001", "0.15", "0.05", "0.1", "0.2", "0.1"))
                .isFailure())
        .isTrue();
    assertThat(
            MatchingWeights.of(Fx.weightMap("-0.1", "0.5", "0.2", "0.1", "0.2", "0.1")).isFailure())
        .isTrue();
    assertThat(MatchingWeights.of(Fx.weightMap("1.0", "0", "0", "0", "0", "0")).isSuccess())
        .isTrue();
    assertThat(
            MatchingWeights.of(Fx.weightMap("1.0001", "0", "0", "0", "0", "-0.0001")).isFailure())
        .isTrue();
    assertThat(
            MatchingWeights.of(Fx.weightMap("0.40001", "0.15", "0.04999", "0.1", "0.2", "0.1"))
                .isFailure())
        .as("more than four decimals")
        .isTrue();
  }

  @Test
  void weightEqualityIsNumeric() {
    MatchingWeights a = MatchingWeights.of(Fx.weightMap("1.0", "0", "0", "0", "0", "0")).value();
    MatchingWeights b = MatchingWeights.of(Fx.weightMap("1.00", "0.0", "0", "0", "0", "0")).value();
    assertThat(a).isEqualTo(b).hasSameHashCodeAs(b);
    assertThat(a).isNotEqualTo(Fx.seedWeights());
    assertThat(a.weightOf(MatchingCriterion.SKILLS)).isEqualByComparingTo("1");
  }

  @Test
  @DisplayName("T-BC11-U03 threshold boundaries")
  void thresholds() {
    assertThat(MatchThreshold.of(-1).error().code()).isEqualTo(MatchingErrors.INVALID_THRESHOLD);
    assertThat(MatchThreshold.of(0).isSuccess()).isTrue();
    assertThat(MatchThreshold.of(100).isSuccess()).isTrue();
    assertThat(MatchThreshold.of(101).error().code()).isEqualTo(MatchingErrors.INVALID_THRESHOLD);
    MatchThreshold t = new MatchThreshold(60);
    assertThat(t.stateFor(60)).isEqualTo(MatchState.ABOVE_THRESHOLD);
    assertThat(t.stateFor(59)).isEqualTo(MatchState.BELOW_THRESHOLD);
  }

  @Test
  void shortlistSizeBoundaries() {
    assertThat(ShortlistSize.of(0).isFailure()).isTrue();
    assertThat(ShortlistSize.of(1).isSuccess()).isTrue();
    assertThat(ShortlistSize.of(1000).isSuccess()).isTrue();
    assertThat(ShortlistSize.of(1001).error().code())
        .isEqualTo(MatchingErrors.INVALID_SHORTLIST_SIZE);
  }

  @Test
  @DisplayName("T-BC11-U51 the seed policy is version 1 with the G-HQ-04 values and no author")
  void seedPolicy() {
    PolicyVersion v = seeded().activeVersion();
    assertThat(v.number().value()).isEqualTo(1);
    assertThat(v.status()).isEqualTo(PolicyStatus.ACTIVE);
    assertThat(v.weights()).isEqualTo(Fx.seedWeights());
    assertThat(v.weights().weightOf(MatchingCriterion.SKILLS)).isEqualByComparingTo("0.40");
    assertThat(v.weights().weightOf(MatchingCriterion.EXPERIENCE)).isEqualByComparingTo("0.20");
    assertThat(v.weights().weightOf(MatchingCriterion.EDUCATION)).isEqualByComparingTo("0.15");
    assertThat(v.weights().weightOf(MatchingCriterion.LOCATION)).isEqualByComparingTo("0.10");
    assertThat(v.weights().weightOf(MatchingCriterion.SALARY)).isEqualByComparingTo("0.10");
    assertThat(v.weights().weightOf(MatchingCriterion.TRAINING)).isEqualByComparingTo("0.05");
    assertThat(v.threshold().value()).isEqualTo(60);
    assertThat(v.shortlistSize().value()).isEqualTo(100);
    assertThat(v.changedBy()).isNull();
    assertThat(v.reason()).isEqualTo("initial policy");
    assertThat(v.rolledBackFrom()).isNull();
  }

  @Test
  @DisplayName("T-BC11-U04 adjust makes version 2 and supersedes version 1")
  void adjust() {
    MatchingPolicy p = seeded();
    var number = p.adjust(Fx.otherWeights(), new MatchThreshold(70), "tune", ADMIN, Fx.T0);
    assertThat(number.value().value()).isEqualTo(2);
    assertThat(p.versions()).hasSize(2);
    assertThat(p.versions().get(0).status()).isEqualTo(PolicyStatus.SUPERSEDED);
    PolicyVersion v2 = p.activeVersion();
    assertThat(v2.number().value()).isEqualTo(2);
    assertThat(v2.weights()).isEqualTo(Fx.otherWeights());
    assertThat(v2.threshold().value()).isEqualTo(70);
    assertThat(v2.shortlistSize().value()).isEqualTo(100);
    assertThat(v2.changedBy()).isEqualTo(ADMIN);
    assertThat(v2.reason()).isEqualTo("tune");
    assertThat(p.versions().stream().filter(v -> v.status() == PolicyStatus.ACTIVE)).hasSize(1);
    assertThat(p.domainEvents())
        .singleElement()
        .isEqualTo(new MatchingPolicyChanged(new PolicyVersionNumber(2), Fx.T0));
  }

  @Test
  void adjustNeedsAReasonOfAtMost500Characters() {
    MatchingPolicy p = seeded();
    for (String bad : new String[] {null, "", "  ", "x".repeat(501)}) {
      assertThat(
              p.adjust(Fx.otherWeights(), new MatchThreshold(70), bad, ADMIN, Fx.T0).error().code())
          .isEqualTo(MatchingErrors.REASON_REQUIRED);
    }
    assertThat(p.versions()).hasSize(1);
    assertThat(p.domainEvents()).isEmpty();
    assertThat(
            p.adjust(Fx.otherWeights(), new MatchThreshold(70), "x".repeat(500), ADMIN, Fx.T0)
                .isSuccess())
        .isTrue();
  }

  @Test
  @DisplayName("T-BC11-U05 roll back makes a new version with the old values")
  void rollBack() {
    MatchingPolicy p = seeded();
    p.adjust(Fx.otherWeights(), new MatchThreshold(70), "tune", ADMIN, Fx.T0);
    p.pullDomainEvents();
    var r = p.rollBack(new PolicyVersionNumber(1), "revert", ADMIN, Fx.T0);
    assertThat(r.value().value()).isEqualTo(3);
    PolicyVersion v3 = p.activeVersion();
    assertThat(v3.weights()).isEqualTo(Fx.seedWeights());
    assertThat(v3.threshold().value()).isEqualTo(60);
    assertThat(v3.rolledBackFrom()).isEqualTo(new PolicyVersionNumber(1));
    assertThat(p.versions().get(0).status()).isEqualTo(PolicyStatus.SUPERSEDED);
    assertThat(p.versions().get(1).status()).isEqualTo(PolicyStatus.SUPERSEDED);
    assertThat(p.versions().get(1).threshold().value()).isEqualTo(70);
    assertThat(p.domainEvents()).hasSize(1);
  }

  @Test
  @DisplayName(
      "T-BC11-U06 roll back to the active or an unknown version, or without a reason, fails")
  void rollBackFailures() {
    MatchingPolicy p = seeded();
    p.adjust(Fx.otherWeights(), new MatchThreshold(70), "tune", ADMIN, Fx.T0);
    assertThat(p.rollBack(new PolicyVersionNumber(2), "r", ADMIN, Fx.T0).error().code())
        .isEqualTo(MatchingErrors.ROLLBACK_TARGET_ACTIVE);
    assertThat(p.rollBack(new PolicyVersionNumber(9), "r", ADMIN, Fx.T0).error().code())
        .isEqualTo(MatchingErrors.POLICY_VERSION_NOT_FOUND);
    assertThat(p.rollBack(new PolicyVersionNumber(1), " ", ADMIN, Fx.T0).error().code())
        .isEqualTo(MatchingErrors.REASON_REQUIRED);
    assertThat(p.rollBack(new PolicyVersionNumber(1), null, ADMIN, Fx.T0).error().code())
        .isEqualTo(MatchingErrors.REASON_REQUIRED);
    assertThat(p.versions()).hasSize(2);
  }

  @Test
  void restoreNeedsExactlyOneActiveVersion() {
    MatchingPolicy p = seeded();
    org.assertj.core.api.Assertions.assertThatThrownBy(
            () -> MatchingPolicy.restore(java.util.List.of(), 0))
        .isInstanceOf(IllegalArgumentException.class);
    assertThat(MatchingPolicy.restore(p.versions(), 4).version()).isEqualTo(4);
  }
}
