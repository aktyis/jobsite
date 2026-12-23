package org.jobsite.jobdiscovery.application.testkit;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.jobdiscovery.domain.model.RecommendedJob;
import org.jobsite.jobdiscovery.domain.port.MatchingQueryPort;

/**
 * Scripted BC-11 port: answers the configured percentages for the asked jobs (jobs without a score
 * are absent, as the provider does), or a failure, or throws. Records every call. The real 800 ms
 * budget is the adapter's and is proved in the integration tests (SyncBudgetIT).
 */
public final class FakeMatchingQueryPort implements MatchingQueryPort {

  /** One recorded {@code matchPercentages} call. */
  public record PercentageCall(JobSeekerId seeker, List<JobPostingId> jobs) {}

  private final Map<JobPostingId, Integer> scores = new LinkedHashMap<>();
  private List<RecommendedJob> recommended = List.of();
  private final List<PercentageCall> percentageCalls = new ArrayList<>();
  private final List<Integer> recommendedLimits = new ArrayList<>();
  private Mode mode = Mode.OK;

  private enum Mode {
    OK,
    FAILURE,
    THROWS
  }

  public FakeMatchingQueryPort score(JobPostingId job, int percentage) {
    scores.put(job, percentage);
    return this;
  }

  public FakeMatchingQueryPort recommended(RecommendedJob... jobs) {
    recommended = List.of(jobs);
    return this;
  }

  public void failWithUnavailable() {
    mode = Mode.FAILURE;
  }

  public void throwing() {
    mode = Mode.THROWS;
  }

  public void heal() {
    mode = Mode.OK;
  }

  public List<PercentageCall> percentageCalls() {
    return List.copyOf(percentageCalls);
  }

  public List<Integer> recommendedLimits() {
    return List.copyOf(recommendedLimits);
  }

  public int calls() {
    return percentageCalls.size() + recommendedLimits.size();
  }

  private <T> Result<T> fault() {
    if (mode == Mode.THROWS) {
      throw new IllegalStateException("BC-11 is down (test)");
    }
    return Result.failure(
        Error.unavailable("JOB_DISCOVERY_MATCHING_UNAVAILABLE", "BC-11 did not answer"));
  }

  @Override
  public Result<Map<JobPostingId, Integer>> matchPercentages(
      JobSeekerId seeker, Collection<JobPostingId> jobs) {
    percentageCalls.add(new PercentageCall(seeker, List.copyOf(jobs)));
    if (mode != Mode.OK) {
      return fault();
    }
    Map<JobPostingId, Integer> out = new LinkedHashMap<>();
    jobs.forEach(j -> {
      if (scores.containsKey(j)) {
        out.put(j, scores.get(j));
      }
    });
    return Result.success(out);
  }

  @Override
  public Result<List<RecommendedJob>> recommendedJobs(JobSeekerId seeker, int limit) {
    recommendedLimits.add(limit);
    if (mode != Mode.OK) {
      return fault();
    }
    return Result.success(recommended.stream().limit(limit).toList());
  }
}
