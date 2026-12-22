package org.jobsite.matching.application.command;

import java.util.Objects;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.matching.domain.model.MatchingPolicy;
import org.jobsite.matching.domain.model.PolicyVersionNumber;

/** Rolls the platform policy back by appending a new version; publishes #18. */
public final class RollBackMatchingPolicyHandler
    implements CommandHandler<RollBackMatchingPolicy, PolicyVersionNumber> {

  private final CommandDependencies d;

  public RollBackMatchingPolicyHandler(CommandDependencies deps) {
    this.d = Objects.requireNonNull(deps, "deps");
  }

  @Override
  public Class<RollBackMatchingPolicy> commandType() {
    return RollBackMatchingPolicy.class;
  }

  @Override
  public Result<PolicyVersionNumber> handle(RollBackMatchingPolicy c) {
    MatchingPolicy policy = d.policies().load();
    Result<PolicyVersionNumber> number =
        policy.rollBack(
            new PolicyVersionNumber(c.toVersion()), c.reason(), c.changedBy(), d.clock().instant());
    return PolicyEvents.publishIfChanged(number, policy, d);
  }
}
