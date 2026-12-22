package org.jobsite.matching.application.query;

import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.matching.domain.model.SeekerMatchingView;

/** Display percentages, also below the threshold (G-XQ-31); withdrawn matches are omitted. */
public final class GetMatchPercentagesHandler
    implements QueryHandler<GetMatchPercentages, Map<JobPostingId, Integer>> {

  /** The most jobs one call may ask for. */
  public static final int MAX_JOBS = 200;

  private final QueryDependencies d;

  public GetMatchPercentagesHandler(QueryDependencies deps) {
    this.d = Objects.requireNonNull(deps, "deps");
  }

  @Override
  public Class<GetMatchPercentages> queryType() {
    return GetMatchPercentages.class;
  }

  @Override
  public Result<Map<JobPostingId, Integer>> handle(GetMatchPercentages q) {
    if (q.jobs().size() > MAX_JOBS) {
      throw new IllegalArgumentException("at most " + MAX_JOBS + " jobs per call");
    }
    Optional<SeekerMatchingView> view = d.seekerViews().findById(q.seeker());
    if (view.isEmpty() || !view.get().active() || q.jobs().isEmpty()) {
      return Result.success(Map.of());
    }
    return Result.success(Map.copyOf(d.matches().findScores(q.seeker(), q.jobs())));
  }
}
