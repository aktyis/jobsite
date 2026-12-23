package org.jobsite.backoffice.domain.model;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;

/** One version of the matching policy. */
public record MatchingPolicySummary(
    int version,
    String status,
    Map<MatchingFactor, BigDecimal> weights,
    int threshold,
    String reason,
    Instant at) {

  public MatchingPolicySummary {
    weights = Map.copyOf(weights);
  }
}
