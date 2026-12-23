package org.jobsite.matching.domain.service;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.matching.domain.model.JobQualificationRequirement;
import org.jobsite.matching.domain.model.Match;
import org.jobsite.matching.domain.model.MatchState;
import org.jobsite.matching.domain.model.RankedCandidate;
import org.jobsite.matching.domain.model.SeekerMatchingView;
import org.jobsite.matching.domain.policy.CandidateVisibilityPolicy;

/**
 * Employer-side ranking (FR-77, FR-91): ABOVE_THRESHOLD matches of visible seekers that meet the
 * job's minimums, by overall descending, then seeker id. No gender input (INV-BC11-20).
 */
public final class CandidateRanker {

  public CandidateRanker() {}

  public List<RankedCandidate> rankCandidates(
      List<Match> jobMatches,
      Map<JobSeekerId, SeekerMatchingView> seekers,
      Optional<JobQualificationRequirement> requirement) {
    return jobMatches.stream()
        .filter(m -> m.state() == MatchState.ABOVE_THRESHOLD)
        .filter(m -> {
          SeekerMatchingView view = seekers.get(m.id().jobSeekerId());
          return view != null
              && CandidateVisibilityPolicy.isPossibleCandidate(view)
              && meetsRequirement(requirement, view);
        })
        .map(m -> new RankedCandidate(m.id().jobSeekerId(), m.score(), m.fitInsight()))
        .sorted(
            Comparator.comparingInt((RankedCandidate c) -> c.score().overall())
                .reversed()
                .thenComparing(RankedCandidate::id, Ids.ascending()))
        .toList();
  }

  private static boolean meetsRequirement(
      Optional<JobQualificationRequirement> requirement, SeekerMatchingView view) {
    if (requirement.isEmpty() || requirement.get().isEmpty()) {
      return true;
    }
    return view.profile() != null && requirement.get().isSatisfiedBy(view.profile());
  }
}
