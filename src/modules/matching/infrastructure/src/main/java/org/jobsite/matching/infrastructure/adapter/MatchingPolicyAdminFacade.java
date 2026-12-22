package org.jobsite.matching.infrastructure.adapter;

import java.math.BigDecimal;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.application.QueryBus;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.AdminId;
import org.jobsite.buildingblocks.sharedkernel.CurrentUser;
import org.jobsite.buildingblocks.sharedkernel.Role;
import org.jobsite.matching.application.command.AdjustMatchingPolicy;
import org.jobsite.matching.application.command.RollBackMatchingPolicy;
import org.jobsite.matching.application.query.GetMatchingPolicy;
import org.jobsite.matching.application.query.GetMatchingPolicyHistory;
import org.jobsite.matching.contracts.api.MatchingPolicyAdminApi;
import org.jobsite.matching.contracts.api.MatchingPolicyView;
import org.jobsite.matching.domain.model.MatchingCriterion;
import org.jobsite.matching.domain.model.MatchingErrors;
import org.jobsite.matching.domain.model.PolicyVersionNumber;

/**
 * {@link MatchingPolicyAdminApi} over the buses. Re-checks the caller (INV-BC11-32): the actor must
 * hold {@code MATCHING_POLICY_OWNER} and {@code changedBy} must be the caller's own admin id,
 * otherwise {@code COMMON_FORBIDDEN} and nothing changes. The buses and {@code CurrentUser} are
 * used at call time only.
 */
public final class MatchingPolicyAdminFacade implements MatchingPolicyAdminApi {

  private final CommandBus commands;
  private final QueryBus queries;
  private final CurrentUser currentUser;

  public MatchingPolicyAdminFacade(CommandBus commands, QueryBus queries, CurrentUser currentUser) {
    this.commands = Objects.requireNonNull(commands, "commands");
    this.queries = Objects.requireNonNull(queries, "queries");
    this.currentUser = Objects.requireNonNull(currentUser, "currentUser");
  }

  @Override
  public Result<Integer> adjust(
      Map<String, BigDecimal> weights, int threshold, String reason, AdminId changedBy) {
    Result<Void> allowed = authorize(changedBy);
    if (allowed.isFailure()) {
      return Result.failure(allowed.error());
    }
    Map<MatchingCriterion, BigDecimal> typed = new EnumMap<>(MatchingCriterion.class);
    for (Map.Entry<String, BigDecimal> e : weights.entrySet()) {
      MatchingCriterion criterion = criterion(e.getKey());
      if (criterion == null) {
        return Result.failure(MatchingErrors.invalidWeights("unknown criterion"));
      }
      typed.put(criterion, e.getValue());
    }
    return number(commands.send(new AdjustMatchingPolicy(typed, threshold, reason, changedBy)));
  }

  @Override
  public Result<Integer> rollBack(int toVersion, String reason, AdminId changedBy) {
    Result<Void> allowed = authorize(changedBy);
    if (allowed.isFailure()) {
      return Result.failure(allowed.error());
    }
    return number(commands.send(new RollBackMatchingPolicy(toVersion, reason, changedBy)));
  }

  @Override
  public MatchingPolicyView activePolicy() {
    return value(queries.ask(new GetMatchingPolicy()));
  }

  @Override
  public List<MatchingPolicyView> history() {
    return value(queries.ask(new GetMatchingPolicyHistory()));
  }

  private Result<Void> authorize(AdminId changedBy) {
    Actor actor = currentUser.actor();
    if (actor == null
        || !actor.roles().contains(Role.MATCHING_POLICY_OWNER)
        || actor.userAccountId() == null
        || changedBy == null
        || !AdminId.forUserAccount(actor.userAccountId()).equals(changedBy)) {
      return Result.failure(
          Error.forbidden(
              "COMMON_FORBIDDEN", "Only the Matching Policy Owner may change the policy."));
    }
    return Result.success();
  }

  private static MatchingCriterion criterion(String key) {
    for (MatchingCriterion c : MatchingCriterion.values()) {
      if (c.name().equals(key)) {
        return c;
      }
    }
    return null;
  }

  private static Result<Integer> number(Result<PolicyVersionNumber> r) {
    return r.isSuccess() ? Result.success(r.value().value()) : Result.failure(r.error());
  }

  private static <T> T value(Result<T> result) {
    if (result.isSuccess()) {
      return result.value();
    }
    throw new IllegalStateException("matching query failed: " + result.error().code());
  }
}
