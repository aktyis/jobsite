package org.jobsite.matching.domain.model;

import java.util.List;
import java.util.Objects;
import org.jobsite.buildingblocks.domain.ValueObject;

/** Strengths, gaps and the overall fit label of one match (INV-BC11-11). */
public record FitInsight(List<InsightItem> strengths, List<InsightItem> gaps, OverallFit overallFit)
    implements ValueObject {

  public FitInsight {
    strengths = List.copyOf(Objects.requireNonNull(strengths, "strengths"));
    gaps = List.copyOf(Objects.requireNonNull(gaps, "gaps"));
    Objects.requireNonNull(overallFit, "overallFit");
  }
}
