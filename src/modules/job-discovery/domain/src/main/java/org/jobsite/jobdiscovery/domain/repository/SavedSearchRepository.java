package org.jobsite.jobdiscovery.domain.repository;

import java.util.List;
import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.jobdiscovery.domain.model.SavedSearch;
import org.jobsite.jobdiscovery.domain.model.SavedSearchId;

/** Saved searches; the version is the optimistic lock. */
public interface SavedSearchRepository {

  Optional<SavedSearch> findById(SavedSearchId id);

  List<SavedSearch> findByOwner(JobSeekerId owner);

  /**
   * True when another saved search of the owner has the normalised name. {@code except} may be
   * null.
   */
  boolean nameTaken(JobSeekerId owner, String normalizedName, SavedSearchId except);

  /** Stores a new or changed saved search (optimistic lock on the version). */
  void save(SavedSearch search);

  void delete(SavedSearchId id);

  int deleteByOwner(JobSeekerId owner);

  /** Sets the suspension copy on all saved searches of the owner; returns how many changed. */
  int setAlertsSuspendedByOwner(JobSeekerId owner, boolean suspended);

  /** A page of all saved searches ordered by id (for the reconciler). */
  default List<SavedSearch> findPage(int offset, int limit) {
    return List.of();
  }

  /** True when the owner has at least one saved search. */
  default boolean existsByOwner(JobSeekerId owner) {
    return !findByOwner(owner).isEmpty();
  }
}
