package org.jobsite.matching.infrastructure.adapter;

import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jobsite.buildingblocks.application.QueryBus;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.matching.application.query.GetMatchPercentages;
import org.jobsite.matching.application.query.GetMatchPercentagesHandler;
import org.jobsite.matching.application.query.GetMatchingPolicy;
import org.jobsite.matching.application.query.GetRecommendedJobs;
import org.jobsite.matching.contracts.api.MatchingPolicyView;
import org.jobsite.matching.contracts.api.RankedResultsReader;
import org.jobsite.matching.contracts.api.RecommendedJobView;
import org.jobsite.matching.domain.model.MatchingCriterion;
import org.jobsite.matching.domain.model.OverallFit;
import org.jobsite.matching.domain.model.RecommendedJob;

/**
 * {@link RankedResultsReader} over the query bus. A failed query is an unchecked {@link
 * IllegalStateException} (BC-12 and BC-14 call it in process); more than 200 ids is an {@link
 * IllegalArgumentException} (G-XQ-31). The buses are used at call time only.
 */
public final class RankedResultsReaderFacade implements RankedResultsReader {

  private final QueryBus queries;

  public RankedResultsReaderFacade(QueryBus queries) {
    this.queries = Objects.requireNonNull(queries, "queries");
  }

  @Override
  public List<RecommendedJobView> recommendedJobs(JobSeekerId jobSeekerId, int limit) {
    Objects.requireNonNull(jobSeekerId, "jobSeekerId");
    if (limit < 1 || limit > 50) {
      throw new IllegalArgumentException("limit must be 1..50, was " + limit);
    }
    List<RecommendedJob> jobs = value(queries.ask(new GetRecommendedJobs(jobSeekerId, limit)));
    if (jobs.isEmpty()) {
      return List.of();
    }
    MatchingPolicyView policy = value(queries.ask(new GetMatchingPolicy()));
    return jobs.stream().map(j -> view(j, policy.threshold())).toList();
  }

  @Override
  public Map<JobPostingId, Integer> matchPercentages(
      JobSeekerId jobSeekerId, Collection<JobPostingId> jobPostingIds) {
    Objects.requireNonNull(jobSeekerId, "jobSeekerId");
    Objects.requireNonNull(jobPostingIds, "jobPostingIds");
    var distinct = new HashSet<>(jobPostingIds);
    if (distinct.size() > GetMatchPercentagesHandler.MAX_JOBS) {
      throw new IllegalArgumentException(
          "at most " + GetMatchPercentagesHandler.MAX_JOBS + " job ids per call");
    }
    return new HashMap<>(value(queries.ask(new GetMatchPercentages(jobSeekerId, distinct))));
  }

  static RecommendedJobView view(RecommendedJob job, int threshold) {
    List<String> top = job.reason().topCriteria().stream().map(MatchingCriterion::name).toList();
    return new RecommendedJobView(
        job.id(),
        job.matchPercentage(),
        OverallFit.of(job.matchPercentage(), threshold).name(),
        job.reason().type().name(),
        top);
  }

  private static <T> T value(Result<T> result) {
    if (result.isSuccess()) {
      return result.value();
    }
    throw new IllegalStateException("matching query failed: " + result.error().code());
  }
}
