package org.jobsite.matching.application.command;

import java.util.LinkedHashMap;
import java.util.Map;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.matching.contracts.events.MatchingWeightsChanged;
import org.jobsite.matching.domain.model.MatchingCriterion;
import org.jobsite.matching.domain.model.MatchingPolicy;
import org.jobsite.matching.domain.model.PolicyVersion;
import org.jobsite.matching.domain.model.PolicyVersionNumber;

/** Saves a changed policy and publishes #18 for its new active version. */
final class PolicyEvents {

  private PolicyEvents() {}

  static Result<PolicyVersionNumber> publishIfChanged(
      Result<PolicyVersionNumber> number, MatchingPolicy policy, CommandDependencies d) {
    if (!number.isSuccess()) {
      return number;
    }
    d.policies().save(policy);
    policy.pullDomainEvents();
    PolicyVersion v = policy.activeVersion();
    Map<String, java.math.BigDecimal> weights = new LinkedHashMap<>();
    for (MatchingCriterion criterion : MatchingCriterion.values()) {
      weights.put(criterion.name(), v.weights().weightOf(criterion));
    }
    d.events()
        .publish(
            new MatchingWeightsChanged(
                v.number().value(),
                v.threshold().value(),
                v.changedBy(),
                weights,
                v.reason(),
                v.rolledBackFrom() == null ? null : v.rolledBackFrom().value()));
    return number;
  }
}
