package org.jobsite.matching.infratest;

import java.time.Instant;
import java.util.EnumMap;
import java.util.List;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.matching.domain.model.ComputationStamp;
import org.jobsite.matching.domain.model.CriterionResult;
import org.jobsite.matching.domain.model.CriterionStatus;
import org.jobsite.matching.domain.model.FitInsight;
import org.jobsite.matching.domain.model.Match;
import org.jobsite.matching.domain.model.MatchId;
import org.jobsite.matching.domain.model.MatchScore;
import org.jobsite.matching.domain.model.MatchThreshold;
import org.jobsite.matching.domain.model.MatchingCriterion;
import org.jobsite.matching.domain.model.OverallFit;
import org.jobsite.matching.domain.model.PolicyVersionNumber;
import org.jobsite.matching.domain.model.ScoringResult;

final class Matches {

  private static final Instant NOW = Instant.parse("2026-12-01T10:00:00Z");

  private Matches() {}

  static ScoringResult result(int overall) {
    return result(overall, 1);
  }

  static ScoringResult result(int overall, int jobVersion) {
    EnumMap<MatchingCriterion, CriterionResult> breakdown = new EnumMap<>(MatchingCriterion.class);
    for (MatchingCriterion c : MatchingCriterion.values()) {
      breakdown.put(c, CriterionResult.of(c, CriterionStatus.UNKNOWN));
    }
    return new ScoringResult(
        new MatchScore(overall, breakdown),
        new FitInsight(List.of(), List.of(), OverallFit.of(overall, 50)),
        new ComputationStamp(new PolicyVersionNumber(1), 1, 0, jobVersion));
  }

  static Match newMatch(JobSeekerId seeker, JobPostingId job, int overall) {
    return Match.compute(
        new MatchId(seeker, job), null, result(overall), new MatchThreshold(50), NOW);
  }
}
