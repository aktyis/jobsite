package org.jobsite.jobdiscovery.domain.model;

import java.util.List;

/** Filters (all must match) and optional boosted clauses (one must match when present). */
public record IndexQuerySpec(List<IndexFilter> filters, List<ShouldClause> should) {

  public IndexQuerySpec {
    filters = List.copyOf(filters);
    should = List.copyOf(should);
  }
}
