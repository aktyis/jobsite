package org.jobsite.activitytracking.domain.repository;

import org.jobsite.activitytracking.domain.model.PurgedSeeker;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/** The tombstones of purged seekers (INV-BC10-10). */
public interface PurgedSeekerRepository {

  boolean exists(JobSeekerId id);

  /** Idempotent: an existing tombstone is kept. */
  void upsert(PurgedSeeker seeker);

  /**
   * Serialises work on one seeker within the current transaction (Q-BC10-P08): a late event and a
   * purge on different instances must not interleave. In-memory stores need no lock.
   */
  default void lockSeeker(JobSeekerId id) {}
}
