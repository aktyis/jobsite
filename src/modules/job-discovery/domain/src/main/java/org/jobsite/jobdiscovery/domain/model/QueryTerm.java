package org.jobsite.jobdiscovery.domain.model;

import java.util.Objects;
import org.jobsite.buildingblocks.domain.ValueObject;
import org.jobsite.buildingblocks.sharedkernel.Language;

/** One term of an expanded query with its BC-09 weight (EXACT 1.0, others 0.7). */
public record QueryTerm(String text, Language language, TermOrigin origin, double weight)
    implements ValueObject {

  public QueryTerm {
    Objects.requireNonNull(text, "text");
    Objects.requireNonNull(origin, "origin");
  }
}
