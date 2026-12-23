package org.jobsite.jobdiscovery.infrastructure.adapter;

import java.time.Duration;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.jobdiscovery.domain.model.JobDiscoveryErrors;
import org.jobsite.jobdiscovery.domain.model.RecommendedJob;
import org.jobsite.jobdiscovery.domain.port.MatchingQueryPort;
import org.jobsite.matching.contracts.api.RankedResultsReader;
import org.springframework.beans.factory.ObjectProvider;

/**
 * BC-11 {@link RankedResultsReader} with a time budget (default 800 ms, INV-BC12-11). A timeout, a
 * rejected call or any exception is a failure the search turns into {@code matchDegraded}.
 */
public final class MatchingQueryAdapter implements MatchingQueryPort {

  /** BC-11 answers at most this many ids per call. */
  static final int MAX_IDS = 200;

  private static final System.Logger LOG = System.getLogger(MatchingQueryAdapter.class.getName());

  private final ObjectProvider<RankedResultsReader> upstream;
  private final BoundedCalls calls;
  private final Duration budget;

  public MatchingQueryAdapter(
      ObjectProvider<RankedResultsReader> upstream, BoundedCalls calls, Duration budget) {
    this.upstream = Objects.requireNonNull(upstream, "upstream");
    this.calls = Objects.requireNonNull(calls, "calls");
    this.budget = Objects.requireNonNull(budget, "budget");
  }

  @Override
  public Result<Map<JobPostingId, Integer>> matchPercentages(
      JobSeekerId seeker, Collection<JobPostingId> jobs) {
    List<JobPostingId> ids = new LinkedHashSet<>(jobs).stream().limit(MAX_IDS).toList();
    try {
      Map<JobPostingId, Integer> map =
          calls.call(budget, () -> upstream.getObject().matchPercentages(seeker, ids));
      return Result.success(new HashMap<>(map));
    } catch (RuntimeException e) {
      return unavailable(e);
    }
  }

  @Override
  public Result<List<RecommendedJob>> recommendedJobs(JobSeekerId seeker, int limit) {
    try {
      var views = calls.call(budget, () -> upstream.getObject().recommendedJobs(seeker, limit));
      return Result.success(
          views.stream()
              .map(v -> new RecommendedJob(v.jobPostingId(), v.matchPercentage()))
              .toList());
    } catch (RuntimeException e) {
      return unavailable(e);
    }
  }

  private static <T> Result<T> unavailable(RuntimeException e) {
    LOG.log(System.Logger.Level.WARNING, "BC-11 call failed: " + e.getClass().getSimpleName());
    return Result.failure(JobDiscoveryErrors.matchingUnavailable());
  }
}
