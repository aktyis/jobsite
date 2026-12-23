package org.jobsite.jobdiscovery.integration.support;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.matching.contracts.api.RankedResultsReader;
import org.jobsite.matching.contracts.api.RecommendedJobView;

/**
 * Fake of the BC-11 {@link RankedResultsReader}: scripted percentages and recommendations; while a
 * latch is installed every call blocks on it (latch, not a sleep: the real budget is proved in
 * SyncBudgetIT). Records the calls.
 */
public final class FakeUpstreamRankedResultsReader implements RankedResultsReader {

  private final Map<JobPostingId, Integer> scores = new ConcurrentHashMap<>();
  private volatile List<RecommendedJobView> recommended = List.of();
  private volatile CountDownLatch blocker;
  private final List<String> calls = new CopyOnWriteArrayList<>();

  public void score(JobPostingId job, int percentage) {
    scores.put(job, percentage);
  }

  public void recommend(JobPostingId job, int percentage) {
    recommended =
        List.of(new RecommendedJobView(job, percentage, "GOOD", "CONTENT_BASED", List.of()));
  }

  /** Every call blocks until {@code latch} is released (at most 60 s, then proceeds). */
  public void blockOn(CountDownLatch latch) {
    blocker = latch;
  }

  public List<String> calls() {
    return List.copyOf(calls);
  }

  public void reset() {
    scores.clear();
    recommended = List.of();
    blocker = null;
    calls.clear();
  }

  private void maybeBlock() {
    CountDownLatch latch = blocker;
    if (latch != null) {
      try {
        latch.await(60, TimeUnit.SECONDS);
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
      }
    }
  }

  @Override
  public List<RecommendedJobView> recommendedJobs(JobSeekerId jobSeekerId, int limit) {
    calls.add("recommendedJobs");
    maybeBlock();
    return recommended.stream().limit(limit).toList();
  }

  @Override
  public Map<JobPostingId, Integer> matchPercentages(
      JobSeekerId jobSeekerId, Collection<JobPostingId> jobPostingIds) {
    calls.add("matchPercentages");
    maybeBlock();
    Map<JobPostingId, Integer> out = new ConcurrentHashMap<>();
    jobPostingIds.forEach(j -> {
      Integer s = scores.get(j);
      if (s != null) {
        out.put(j, s);
      }
    });
    return out;
  }
}
