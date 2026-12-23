package org.jobsite.jobposting.domain.model;

import java.util.List;

public record JobPostingPage(List<JobPosting> items, long totalItems) {
  public JobPostingPage {
    items = List.copyOf(items);
  }
}
