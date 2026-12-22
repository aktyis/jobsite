package org.jobsite.matching.domain.model;

import java.util.Set;

/** Result of {@code Shortlist.regenerate}. */
public record ShortlistRefresh(
    int generatedCount, Set<org.jobsite.buildingblocks.sharedkernel.JobSeekerId> newlyAdded) {

  public ShortlistRefresh {
    newlyAdded = Set.copyOf(newlyAdded);
  }
}
