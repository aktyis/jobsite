package org.jobsite.cvjobanalysis.domain.model;

import java.util.Objects;
import org.jobsite.buildingblocks.domain.ValueObject;
import org.jobsite.buildingblocks.sharedkernel.Language;

/** One term of an expanded query. */
public record QueryTerm(String text, Language language, TermOrigin origin, double weight)
    implements ValueObject {

  public QueryTerm {
    Objects.requireNonNull(text, "text");
    Objects.requireNonNull(language, "language");
    Objects.requireNonNull(origin, "origin");
  }
}
