package org.jobsite.jobdiscovery.domain.port;

import java.util.List;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.jobdiscovery.domain.model.JobListingDocument;
import org.jobsite.jobdiscovery.domain.model.SavedSearchId;
import org.jobsite.jobdiscovery.domain.model.SavedSearchQueryDocument;

/**
 * The percolator index of saved-search queries (alias {@code saved_search_queries}). PostgreSQL
 * stays the source of truth; this index is a pre-filter.
 */
public interface SavedSearchQueryIndex {

  void upsert(SavedSearchQueryDocument doc);

  void delete(SavedSearchId id);

  /** Deletes the documents of the owner; returns how many. Never deferred, fails loudly. */
  int deleteByOwner(JobSeekerId owner);

  void setAlertsSuspendedByOwner(JobSeekerId owner, boolean suspended);

  /** The saved searches whose stored query matches the listing, alerts on and not suspended. */
  List<SavedSearchId> percolate(JobListingDocument listing);

  /** A page of the ids of all stored documents (for the reconciler). */
  default List<SavedSearchId> listIds(int offset, int limit) {
    return List.of();
  }
}
