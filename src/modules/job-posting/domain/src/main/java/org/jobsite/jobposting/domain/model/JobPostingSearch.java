package org.jobsite.jobposting.domain.model;

import java.util.Set;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;

/** Filter of a postings page; null / empty parts do not filter. */
public record JobPostingSearch(
    Set<JobPostingStatus> statuses, SourceType source, EmployerId employerId) {
  public JobPostingSearch {
    statuses = statuses == null ? Set.of() : Set.copyOf(statuses);
  }
}
