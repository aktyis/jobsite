package org.jobsite.employer.domain.model;

import java.util.List;

/** One page of an employer search and the total number of matches. */
public record EmployerSearchPage(List<Employer> items, long totalItems) {

  public EmployerSearchPage {
    items = List.copyOf(items);
  }
}
