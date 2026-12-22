package org.jobsite.matching.application.query;

import java.util.List;
import java.util.Objects;
import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.matching.domain.model.RecommendedJob;

/** In-process read for BC-10 and others: the recommended jobs of a seeker. */
public final class GetRecommendedJobsHandler
    implements QueryHandler<GetRecommendedJobs, List<RecommendedJob>> {

  private final SeekerRecommendations recommendations;

  public GetRecommendedJobsHandler(QueryDependencies deps) {
    this.recommendations = new SeekerRecommendations(Objects.requireNonNull(deps, "deps"));
  }

  @Override
  public Class<GetRecommendedJobs> queryType() {
    return GetRecommendedJobs.class;
  }

  @Override
  public Result<List<RecommendedJob>> handle(GetRecommendedJobs q) {
    return Result.success(
        recommendations.of(q.seeker(), q.limit()).stream()
            .map(SeekerRecommendations.Entry::job)
            .toList());
  }
}
