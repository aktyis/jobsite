package org.jobsite.matching.domain.service;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.EnumMap;
import java.util.Map;
import org.jobsite.matching.domain.model.MatchThreshold;
import org.jobsite.matching.domain.model.MatchingCriterion;
import org.jobsite.matching.domain.model.MatchingPolicy;
import org.jobsite.matching.domain.model.MatchingWeights;
import org.jobsite.matching.domain.model.ShortlistSize;

/** Builds the seed policy (G-HQ-04). */
public final class MatchingPolicyFactory {

  public static final int SEED_THRESHOLD = 60;

  public MatchingPolicyFactory() {}

  public MatchingPolicy seedDefault(Instant now) {
    Map<MatchingCriterion, BigDecimal> w = new EnumMap<>(MatchingCriterion.class);
    w.put(MatchingCriterion.SKILLS, new BigDecimal("0.40"));
    w.put(MatchingCriterion.EXPERIENCE, new BigDecimal("0.20"));
    w.put(MatchingCriterion.EDUCATION, new BigDecimal("0.15"));
    w.put(MatchingCriterion.LOCATION, new BigDecimal("0.10"));
    w.put(MatchingCriterion.SALARY, new BigDecimal("0.10"));
    w.put(MatchingCriterion.TRAINING, new BigDecimal("0.05"));
    return MatchingPolicy.seed(
        MatchingWeights.of(w).value(),
        new MatchThreshold(SEED_THRESHOLD),
        new ShortlistSize(ShortlistSize.DEFAULT),
        now);
  }
}
