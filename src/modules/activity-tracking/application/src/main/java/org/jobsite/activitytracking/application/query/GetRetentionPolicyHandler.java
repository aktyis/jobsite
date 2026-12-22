package org.jobsite.activitytracking.application.query;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import org.jobsite.activitytracking.domain.model.ActivityType;
import org.jobsite.activitytracking.domain.policy.RetentionPolicy;
import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.buildingblocks.domain.Result;

/** Lists the retention rules (US-81 AC1). */
public final class GetRetentionPolicyHandler
    implements QueryHandler<GetRetentionPolicyQuery, List<RetentionRuleView>> {

  private final RetentionPolicy policy;

  public GetRetentionPolicyHandler(RetentionPolicy policy) {
    this.policy = Objects.requireNonNull(policy, "policy");
  }

  @Override
  public Class<GetRetentionPolicyQuery> queryType() {
    return GetRetentionPolicyQuery.class;
  }

  @Override
  public Result<List<RetentionRuleView>> handle(GetRetentionPolicyQuery query) {
    return Result.success(
        Arrays.stream(ActivityType.values())
            .map(type ->
                policy
                    .retentionOf(type)
                    .map(d -> new RetentionRuleView(type.name(), d.toString(), false))
                    .orElseGet(() ->
                        new RetentionRuleView(type.name(), RetentionRuleView.BUSINESS_KEPT, true)))
            .toList());
  }
}
