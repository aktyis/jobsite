package org.jobsite.architecture;

import static org.assertj.core.api.Assertions.assertThat;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.lang.EvaluationResult;
import java.util.stream.Stream;
import org.jobsite.architecture.rules.JobSiteRules;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * Positive control: a fixture module written the way Foundations prescribes (aggregate, VOs, typed
 * ID, domain event, contracts, handlers, subscriber, adapter, JPA entity, controller, DTOs) passes
 * every rule, so the rules do not bite legal code.
 */
@DisplayName("Good fixture passes every rule (no false positives)")
class GoodSampleTest {

  private static final JavaClasses GOOD = Fixtures.goodClasses();

  static Stream<String> ruleIds() {
    return new JobSiteRules(Fixtures.good()).all().keySet().stream();
  }

  @Test
  void good_fixture_is_not_empty() {
    assertThat(GOOD.size()).isGreaterThan(30);
  }

  @ParameterizedTest(name = "{0} passes on the good fixture")
  @MethodSource("ruleIds")
  void rule_passes_on_good_fixture(String ruleId) {
    EvaluationResult result = new JobSiteRules(Fixtures.good()).all().get(ruleId).evaluate(GOOD);
    assertThat(result.getFailureReport().getDetails()).as(ruleId).isEmpty();
  }
}
