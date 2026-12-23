package org.jobsite.matching.domain.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.matching.domain.model.BehaviorProfile;
import org.jobsite.matching.domain.model.BehaviorWeight;

/**
 * Collaborative score per job (0..100): the summed weight of neighbours on jobs the seeker has not
 * engaged, normalised by the maximum (package 7.2). Neighbours must share an engaged job.
 */
public final class CollaborativeScorer {

  public CollaborativeScorer() {}

  public Map<JobPostingId, Integer> score(BehaviorProfile self, List<BehaviorProfile> neighbours) {
    if (self.signals().isEmpty()) {
      return Map.of();
    }
    Map<JobPostingId, BigDecimal> raw = new HashMap<>();
    for (BehaviorProfile n : neighbours) {
      if (n.jobSeekerId().equals(self.jobSeekerId()) || !sharesEngagedJob(self, n)) {
        continue;
      }
      for (Map.Entry<JobPostingId, BehaviorWeight> e : n.signals().entrySet()) {
        if (!self.signals().containsKey(e.getKey())) {
          raw.merge(e.getKey(), e.getValue().totalWeight(), BigDecimal::add);
        }
      }
    }
    BigDecimal max = raw.values().stream().max(BigDecimal::compareTo).orElse(BigDecimal.ZERO);
    if (max.signum() <= 0) {
      return Map.of();
    }
    Map<JobPostingId, Integer> scores = new HashMap<>();
    raw.forEach((job, value) ->
        scores.put(
            job,
            value
                .multiply(BigDecimal.valueOf(100))
                .divide(max, 0, RoundingMode.HALF_UP)
                .intValue()));
    return scores;
  }

  private static boolean sharesEngagedJob(BehaviorProfile self, BehaviorProfile other) {
    return other.signals().keySet().stream().anyMatch(self.signals()::containsKey);
  }
}
