package org.jobsite.matching.application.query;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.matching.contracts.api.MatchingPolicyView;
import org.jobsite.matching.domain.model.PolicyVersion;

/** All policy versions, newest first. */
public final class GetMatchingPolicyHistoryHandler
    implements QueryHandler<GetMatchingPolicyHistory, List<MatchingPolicyView>> {

  private final QueryDependencies d;

  public GetMatchingPolicyHistoryHandler(QueryDependencies deps) {
    this.d = Objects.requireNonNull(deps, "deps");
  }

  @Override
  public Class<GetMatchingPolicyHistory> queryType() {
    return GetMatchingPolicyHistory.class;
  }

  @Override
  public Result<List<MatchingPolicyView>> handle(GetMatchingPolicyHistory q) {
    List<PolicyVersion> versions = new ArrayList<>(d.policies().load().versions());
    Collections.reverse(versions);
    return Result.success(versions.stream().map(PolicyViews::of).toList());
  }
}
