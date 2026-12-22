package org.jobsite.cvjobanalysis.domain.repository;

import java.time.Instant;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/** Tombstones of purged seekers (INV-BC09-11). */
public interface PurgedSeekerRepository {
  boolean isPurged(JobSeekerId id);

  /** Records the tombstone; an existing one stays untouched. */
  void markPurged(JobSeekerId id, Instant purgedAt);
}
