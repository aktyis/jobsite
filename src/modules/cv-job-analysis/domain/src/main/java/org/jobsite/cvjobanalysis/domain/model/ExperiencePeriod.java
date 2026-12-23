package org.jobsite.cvjobanalysis.domain.model;

import java.time.YearMonth;
import java.util.Objects;
import org.jobsite.buildingblocks.domain.ValueObject;
import org.jobsite.buildingblocks.sharedkernel.OccupationCode;

/** One confirmed work period; {@code to == null} means ongoing, the occupation may be unknown. */
public record ExperiencePeriod(YearMonth from, YearMonth to, OccupationCode occupation)
    implements ValueObject {

  public ExperiencePeriod {
    Objects.requireNonNull(from, "from");
  }
}
