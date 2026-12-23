package org.jobsite.jobdiscovery.application.query;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.jobdiscovery.domain.model.RecommendedJob;
import org.jobsite.jobdiscovery.domain.port.MatchingQueryPort;

/** BC-11 calls that never throw: a failure or an exception becomes {@code null} (= degraded). */
final class MatchLookup {

  private static final System.Logger LOG = System.getLogger(MatchLookup.class.getName());

  private final MatchingQueryPort matching;

  MatchLookup(MatchingQueryPort matching) {
    this.matching = Objects.requireNonNull(matching, "matching");
  }

  /** The percentages, or null when BC-11 could not answer. */
  Map<JobPostingId, Integer> percentages(JobSeekerId seeker, Collection<JobPostingId> jobs) {
    try {
      Result<Map<JobPostingId, Integer>> r = matching.matchPercentages(seeker, jobs);
      return r.isSuccess() ? r.value() : null;
    } catch (RuntimeException e) {
      LOG.log(System.Logger.Level.WARNING, "matching failed: " + e.getClass().getSimpleName());
      return null;
    }
  }

  /** The recommendations, or null when BC-11 could not answer. */
  List<RecommendedJob> recommended(JobSeekerId seeker, int limit) {
    try {
      Result<List<RecommendedJob>> r = matching.recommendedJobs(seeker, limit);
      return r.isSuccess() ? r.value() : null;
    } catch (RuntimeException e) {
      LOG.log(System.Logger.Level.WARNING, "matching failed: " + e.getClass().getSimpleName());
      return null;
    }
  }
}
