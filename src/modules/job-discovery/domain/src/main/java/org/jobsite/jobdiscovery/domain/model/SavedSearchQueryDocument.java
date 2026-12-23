package org.jobsite.jobdiscovery.domain.model;

import java.util.Objects;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/** What the percolator index stores for a saved search. */
public record SavedSearchQueryDocument(
    SavedSearchId savedSearchId,
    JobSeekerId ownerId,
    boolean alertEnabled,
    boolean alertsSuspended,
    IndexQuerySpec query) {

  public SavedSearchQueryDocument {
    Objects.requireNonNull(savedSearchId, "savedSearchId");
    Objects.requireNonNull(ownerId, "ownerId");
    Objects.requireNonNull(query, "query");
  }
}
