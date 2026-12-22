package org.jobsite.matching.domain.service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.matching.domain.model.CriterionResult;
import org.jobsite.matching.domain.model.CriterionStatus;
import org.jobsite.matching.domain.model.MatchingCriterion;
import org.jobsite.matching.domain.model.PolicyVersion;
import org.jobsite.matching.domain.model.RankedJob;
import org.jobsite.matching.domain.model.ReasonType;
import org.jobsite.matching.domain.model.RecommendationReason;
import org.jobsite.matching.domain.model.RecommendedJob;

/**
 * Combines the content-based percentage with the collaborative score when the seeker consents:
 * {@code round(0.8 * match + 0.2 * collab)} (FR-85, FR-87). Only jobs already ranked qualify, so
 * the threshold always holds (INV-BC11-08). The order is the combined score plus the preference
 * boost of the ranking key (FR-89); ties keep the ranked order.
 */
public final class JobRecommender {

  static final int COLLABORATIVE_FLOOR = 50;
  static final int TOP_CRITERIA = 3;

  public JobRecommender() {}

  public List<RecommendedJob> recommend(
      List<RankedJob> ranked,
      Map<JobPostingId, Integer> collaborativeScores,
      boolean consent,
      int limit,
      PolicyVersion policy) {
    List<RecommendedJob> all = new ArrayList<>();
    Map<JobPostingId, Integer> boost = new HashMap<>();
    for (RankedJob job : ranked) {
      boost.put(job.id(), job.rankingKey() - job.matchPercentage());
      int collab = consent ? collaborativeScores.getOrDefault(job.id(), 0) : 0;
      int combined = consent ? combine(job.matchPercentage(), collab) : job.matchPercentage();
      ReasonType type =
          consent && isCollaborative(job.matchPercentage(), collab, policy.threshold().value())
              ? ReasonType.COLLABORATIVE
              : ReasonType.CONTENT_BASED;
      all.add(
          new RecommendedJob(
              job.id(),
              job.matchPercentage(),
              combined,
              new RecommendationReason(type, topCriteria(job, policy))));
    }
    return all.stream()
        .sorted(
            Comparator.comparingInt((RecommendedJob j) -> j.combinedScore() + boost.get(j.id()))
                .reversed())
        .limit(limit)
        .toList();
  }

  /** {@code round_half_up(0.8 * match + 0.2 * collab)} in integers. */
  static int combine(int match, int collab) {
    return (8 * match + 2 * collab + 5) / 10;
  }

  static boolean isCollaborative(int match, int collab, int threshold) {
    return collab >= COLLABORATIVE_FLOOR && 2 * collab > 8 * (match - threshold);
  }

  private static List<MatchingCriterion> topCriteria(RankedJob job, PolicyVersion policy) {
    Map<MatchingCriterion, BigDecimal> contribution =
        job.score().breakdown().values().stream()
            .filter(r -> r.status() == CriterionStatus.SCORED && r.score() > 0)
            .collect(
                Collectors.toMap(
                    CriterionResult::criterion,
                    r ->
                        policy
                            .weights()
                            .weightOf(r.criterion())
                            .multiply(BigDecimal.valueOf(r.score()))));
    return contribution.entrySet().stream()
        .filter(e -> e.getValue().signum() > 0)
        .sorted(
            Map.Entry.<MatchingCriterion, BigDecimal>comparingByValue()
                .reversed()
                .thenComparing(Map.Entry.comparingByKey()))
        .limit(TOP_CRITERIA)
        .map(Map.Entry::getKey)
        .toList();
  }
}
