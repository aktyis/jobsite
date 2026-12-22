package org.jobsite.matching.application.query;

import java.util.Objects;
import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.matching.contracts.api.MatchingPolicyView;

/** The active policy version. */
public final class GetMatchingPolicyHandler
    implements QueryHandler<GetMatchingPolicy, MatchingPolicyView> {

  private final QueryDependencies d;

  public GetMatchingPolicyHandler(QueryDependencies deps) {
    this.d = Objects.requireNonNull(deps, "deps");
  }

  @Override
  public Class<GetMatchingPolicy> queryType() {
    return GetMatchingPolicy.class;
  }

  @Override
  public Result<MatchingPolicyView> handle(GetMatchingPolicy q) {
    return Result.success(PolicyViews.of(d.policies().load().activeVersion()));
  }
}
