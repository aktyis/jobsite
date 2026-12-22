package org.jobsite.matching.domain.model;

import java.util.Map;
import org.jobsite.buildingblocks.domain.ValueObject;
import org.jobsite.buildingblocks.sharedkernel.OccupationCode;

/** Years of experience in total and per occupation. */
public record ExperienceSummary(int totalYears, Map<OccupationCode, Integer> yearsByOccupation)
    implements ValueObject {

  public ExperienceSummary {
    if (totalYears < 0) {
      throw new IllegalArgumentException("totalYears must be >= 0, was " + totalYears);
    }
    yearsByOccupation = yearsByOccupation == null ? Map.of() : Map.copyOf(yearsByOccupation);
  }
}
