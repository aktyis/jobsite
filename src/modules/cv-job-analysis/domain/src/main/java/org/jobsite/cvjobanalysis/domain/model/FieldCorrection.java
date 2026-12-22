package org.jobsite.cvjobanalysis.domain.model;

import java.time.Instant;
import java.util.Objects;
import org.jobsite.buildingblocks.domain.ValueObject;

/** The seeker's corrected value of a field; kept next to the original (INV-BC09-04). */
public record FieldCorrection(String correctedValue, Instant correctedAt) implements ValueObject {

  public FieldCorrection {
    Objects.requireNonNull(correctedValue, "correctedValue");
    Objects.requireNonNull(correctedAt, "correctedAt");
  }
}
