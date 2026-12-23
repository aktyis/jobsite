package org.jobsite.cvjobanalysis.domain.model;

import java.util.Map;
import java.util.Objects;
import org.jobsite.buildingblocks.domain.ValueObject;
import org.jobsite.buildingblocks.sharedkernel.OccupationCode;

/** Years of experience of a seeker; absent (null in the profile) when unknown, never 0. */
public record ExperienceSummary(int totalYears, Map<OccupationCode, Integer> yearsByOccupation)
    implements ValueObject {

  public ExperienceSummary {
    Objects.requireNonNull(yearsByOccupation, "yearsByOccupation");
    if (totalYears < 0) {
      throw new IllegalArgumentException("totalYears must be >= 0");
    }
    for (Integer years : yearsByOccupation.values()) {
      if (years == null || years < 0 || years > totalYears) {
        throw new IllegalArgumentException("years by occupation must be 0..totalYears");
      }
    }
    yearsByOccupation = Map.copyOf(yearsByOccupation);
  }
}
