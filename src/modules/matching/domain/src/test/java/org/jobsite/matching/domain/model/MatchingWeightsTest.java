package org.jobsite.matching.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.Map;
import org.jobsite.matching.domain.Fx;
import org.junit.jupiter.api.Test;

class MatchingWeightsTest {

  private static Map<MatchingCriterion, BigDecimal> with(MatchingCriterion c, String value) {
    Map<MatchingCriterion, BigDecimal> m =
        Fx.weightMap("0.40", "0.15", "0.05", "0.10", "0.20", "0.10");
    m.put(c, new BigDecimal(value));
    return m;
  }

  private static String code(Map<MatchingCriterion, BigDecimal> m) {
    return MatchingWeights.of(m).error().code();
  }

  @Test
  void aWeightOfExactlyZeroOrOneIsAccepted() {
    assertThat(MatchingWeights.of(Fx.weightMap("1", "0", "0", "0", "0", "0")).isSuccess()).isTrue();
    assertThat(MatchingWeights.of(Fx.weightMap("0", "0", "0", "0", "0", "1")).isSuccess()).isTrue();
  }

  @Test
  void aWeightBelowZeroOrAboveOneIsRejected() {
    Map<MatchingCriterion, BigDecimal> negative =
        Fx.weightMap("-0.0001", "0.5", "0.2", "0.1", "0.1999", "0.2");
    assertThat(code(negative)).isEqualTo(MatchingErrors.INVALID_WEIGHTS);
    Map<MatchingCriterion, BigDecimal> big = Fx.weightMap("1.0001", "0", "0", "0", "0", "-0.0001");
    assertThat(code(big)).isEqualTo(MatchingErrors.INVALID_WEIGHTS);
  }

  @Test
  void fourDecimalsPassAndFiveFail() {
    assertThat(
            MatchingWeights.of(Fx.weightMap("0.4001", "0.1499", "0.05", "0.1", "0.2", "0.1"))
                .isSuccess())
        .isTrue();
    assertThat(code(Fx.weightMap("0.40001", "0.14999", "0.05", "0.1", "0.2", "0.1")))
        .isEqualTo(MatchingErrors.INVALID_WEIGHTS);
    assertThat(
            MatchingWeights.of(
                    Fx.weightMap("0.40000", "0.15000", "0.05000", "0.10000", "0.20000", "0.10000"))
                .isSuccess())
        .as("trailing zeros do not count")
        .isTrue();
  }

  @Test
  void theSumMustBeExactlyOne() {
    assertThat(code(Fx.weightMap("0.40", "0.15", "0.05", "0.10", "0.20", "0.0999")))
        .isEqualTo(MatchingErrors.INVALID_WEIGHTS);
    assertThat(code(Fx.weightMap("0.40", "0.15", "0.05", "0.10", "0.20", "0.1001")))
        .isEqualTo(MatchingErrors.INVALID_WEIGHTS);
    assertThat(
            MatchingWeights.of(Fx.weightMap("0.40", "0.15", "0.05", "0.10", "0.20", "0.10"))
                .isSuccess())
        .isTrue();
  }

  @Test
  void everyCriterionMustBePresent() {
    for (MatchingCriterion c : MatchingCriterion.values()) {
      Map<MatchingCriterion, BigDecimal> m =
          Fx.weightMap("0.40", "0.15", "0.05", "0.10", "0.20", "0.10");
      m.remove(c);
      assertThat(code(m)).as("missing %s", c).isEqualTo(MatchingErrors.INVALID_WEIGHTS);
    }
    assertThat(code(null)).isEqualTo(MatchingErrors.INVALID_WEIGHTS);
    assertThat(with(MatchingCriterion.SKILLS, "0.40")).hasSize(6);
  }

  @Test
  void theConstructorThrowsWhereOfReturnsAFailure() {
    Map<MatchingCriterion, BigDecimal> bad = Fx.weightMap("0.5", "0.5", "0.5", "0", "0", "0");
    assertThatThrownBy(() -> new MatchingWeights(bad)).isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new MatchingWeights(null))
        .isInstanceOf(IllegalArgumentException.class);
    assertThat(MatchingWeights.of(bad).isSuccess()).isFalse();
  }

  @Test
  void equalityIgnoresTheScale() {
    MatchingWeights a = MatchingWeights.of(Fx.weightMap("1.0", "0", "0", "0", "0", "0")).value();
    MatchingWeights b =
        MatchingWeights.of(Fx.weightMap("1.00", "0.0", "0.00", "0", "0", "0.000")).value();
    assertThat(a).isEqualTo(b).hasSameHashCodeAs(b);
    MatchingWeights c = MatchingWeights.of(Fx.weightMap("0.9", "0.1", "0", "0", "0", "0")).value();
    assertThat(a).isNotEqualTo(c).isNotEqualTo(null).isNotEqualTo("x");
    assertThat(a.hashCode()).isNotEqualTo(c.hashCode());
  }

  @Test
  void theValuesAreNotModifiableAndNotTiedToTheInput() {
    Map<MatchingCriterion, BigDecimal> input =
        Fx.weightMap("0.40", "0.15", "0.05", "0.10", "0.20", "0.10");
    MatchingWeights w = MatchingWeights.of(input).value();
    input.put(MatchingCriterion.SKILLS, BigDecimal.ZERO);
    assertThat(w.weightOf(MatchingCriterion.SKILLS)).isEqualByComparingTo("0.40");
    assertThatThrownBy(() -> w.values().put(MatchingCriterion.SKILLS, BigDecimal.ONE))
        .isInstanceOf(UnsupportedOperationException.class);
    assertThat(w.toString()).startsWith("MatchingWeights");
  }
}
