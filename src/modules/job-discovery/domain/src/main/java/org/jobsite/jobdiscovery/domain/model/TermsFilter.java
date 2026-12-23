package org.jobsite.jobdiscovery.domain.model;

import java.util.List;

/** Matches when the value (or any element of a multi-valued field) equals any of the values. */
public record TermsFilter(String field, List<String> values) implements IndexFilter {

  public TermsFilter {
    values = List.copyOf(values);
  }
}
