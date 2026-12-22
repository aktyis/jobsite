package org.jobsite.matching.domain.service;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.matching.domain.model.JobMatchingView;
import org.jobsite.matching.domain.model.JobPreference;
import org.jobsite.matching.domain.model.Match;
import org.jobsite.matching.domain.model.MatchState;
import org.jobsite.matching.domain.model.RankedJob;
import org.jobsite.matching.domain.policy.PreferenceConstraintPolicy;

/**
 * Seeker-side ranking (FR-76): ABOVE_THRESHOLD matches of recommendable, not dismissed jobs, by
 * {@code overall + preference boost} descending, then overall descending, then job id. Education is
 * never a filter here (INV-BC11-33).
 */
public final class JobRanker {

  public JobRanker() {}

  public List<RankedJob> rankJobs(
      List<Match> seekerMatches,
      Map<JobPostingId, JobMatchingView> jobs,
      JobPreference pref,
      Set<JobPostingId> dismissed) {
    return seekerMatches.stream()
        .filter(m -> m.state() == MatchState.ABOVE_THRESHOLD)
        .filter(m -> !dismissed.contains(m.id().jobPostingId()))
        .filter(m -> {
          JobMatchingView view = jobs.get(m.id().jobPostingId());
          return view != null && view.recommendable();
        })
        .map(m -> {
          JobMatchingView view = jobs.get(m.id().jobPostingId());
          int overall = m.score().overall();
          int boost = PreferenceConstraintPolicy.preferenceBoost(pref, view.profile());
          return new RankedJob(
              m.id().jobPostingId(),
              overall,
              overall + boost,
              m.fitInsight().overallFit(),
              m.score(),
              m.fitInsight());
        })
        .sorted(
            Comparator.comparingInt(RankedJob::rankingKey)
                .reversed()
                .thenComparing(Comparator.comparingInt(RankedJob::matchPercentage).reversed())
                .thenComparing(RankedJob::id, Ids.ascending()))
        .toList();
  }
}
