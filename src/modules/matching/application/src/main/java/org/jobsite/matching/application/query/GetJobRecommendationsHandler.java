package org.jobsite.matching.application.query;

import java.util.List;
import java.util.Objects;
import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.buildingblocks.contracts.Page;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.Role;

/** The ranked jobs of the acting seeker, one page. */
public final class GetJobRecommendationsHandler
    implements QueryHandler<GetJobRecommendations, Page<RecommendedJobItem>> {

  private final SeekerRecommendations recommendations;

  public GetJobRecommendationsHandler(QueryDependencies deps) {
    this.recommendations = new SeekerRecommendations(Objects.requireNonNull(deps, "deps"));
  }

  @Override
  public Class<GetJobRecommendations> queryType() {
    return GetJobRecommendations.class;
  }

  @Override
  public Result<Page<RecommendedJobItem>> handle(GetJobRecommendations q) {
    if (q.actor() == null
        || q.actor().userAccountId() == null
        || !q.actor().hasRole(Role.JOB_SEEKER)) {
      return Result.failure(Error.forbidden("COMMON_FORBIDDEN", "Only a job seeker may do this."));
    }
    List<SeekerRecommendations.Entry> all =
        recommendations.of(
            JobSeekerId.forUserAccount(q.actor().userAccountId()), Integer.MAX_VALUE);
    int from = (int) Math.min((long) q.page() * q.size(), all.size());
    int to = (int) Math.min((long) from + q.size(), all.size());
    List<RecommendedJobItem> items =
        all.subList(from, to).stream()
            .map(e ->
                new RecommendedJobItem(
                    e.job().id(),
                    e.job().matchPercentage(),
                    e.ranked().fit(),
                    e.job().reason(),
                    e.ranked().insight().strengths(),
                    e.ranked().insight().gaps()))
            .toList();
    return Result.success(new Page<>(items, q.page(), q.size(), all.size()));
  }
}
