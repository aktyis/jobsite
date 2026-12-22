package org.jobsite.matching.application.command;

import java.util.Objects;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.matching.domain.model.MatchThreshold;
import org.jobsite.matching.domain.model.MatchingPolicy;
import org.jobsite.matching.domain.model.MatchingWeights;
import org.jobsite.matching.domain.model.PolicyVersionNumber;

/** Adjusts the platform policy; publishes #18. The role is checked by the facade (A48). */
public final class AdjustMatchingPolicyHandler
    implements CommandHandler<AdjustMatchingPolicy, PolicyVersionNumber> {

  private final CommandDependencies d;

  public AdjustMatchingPolicyHandler(CommandDependencies deps) {
    this.d = Objects.requireNonNull(deps, "deps");
  }

  @Override
  public Class<AdjustMatchingPolicy> commandType() {
    return AdjustMatchingPolicy.class;
  }

  @Override
  public Result<PolicyVersionNumber> handle(AdjustMatchingPolicy c) {
    Result<MatchingWeights> weights = MatchingWeights.of(c.weights());
    if (!weights.isSuccess()) {
      return Result.failure(weights.error());
    }
    Result<MatchThreshold> threshold = MatchThreshold.of(c.threshold());
    if (!threshold.isSuccess()) {
      return Result.failure(threshold.error());
    }
    MatchingPolicy policy = d.policies().load();
    Result<PolicyVersionNumber> number =
        policy.adjust(
            weights.value(), threshold.value(), c.reason(), c.changedBy(), d.clock().instant());
    return PolicyEvents.publishIfChanged(number, policy, d);
  }
}
