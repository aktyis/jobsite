package org.jobsite.matching.application.query;

import java.util.LinkedHashMap;
import java.util.Map;
import org.jobsite.matching.contracts.api.MatchingPolicyView;
import org.jobsite.matching.domain.model.MatchingCriterion;
import org.jobsite.matching.domain.model.PolicyVersion;

/** Maps the policy aggregate to the published view. */
final class PolicyViews {

  private PolicyViews() {}

  static MatchingPolicyView of(PolicyVersion v) {
    Map<String, java.math.BigDecimal> weights = new LinkedHashMap<>();
    for (MatchingCriterion criterion : MatchingCriterion.values()) {
      weights.put(criterion.name(), v.weights().weightOf(criterion));
    }
    return new MatchingPolicyView(
        v.number().value(),
        v.status().name(),
        weights,
        v.threshold().value(),
        v.shortlistSize().value(),
        v.changedBy(),
        v.changedAt(),
        v.reason(),
        v.rolledBackFrom() == null ? null : v.rolledBackFrom().value());
  }
}
