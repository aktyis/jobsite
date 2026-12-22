package org.jobsite.cvjobanalysis.domain.model;

import java.util.Objects;
import org.jobsite.buildingblocks.domain.ValueObject;

/** The seeker's decision on one suggested field. */
public sealed interface ReviewDecision extends ValueObject {

  /** The suggestion was accepted as is. */
  record Accepted() implements ReviewDecision {}

  /** The suggestion was rejected (deleted). */
  record Rejected() implements ReviewDecision {}

  /** The suggestion was corrected to a new value. */
  record Corrected(String value) implements ReviewDecision {
    public Corrected {
      Objects.requireNonNull(value, "value");
    }
  }
}
