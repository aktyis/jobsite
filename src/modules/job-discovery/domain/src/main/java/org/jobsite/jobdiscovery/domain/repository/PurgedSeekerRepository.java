package org.jobsite.jobdiscovery.domain.repository;

import java.time.Instant;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/** Tombstones of purged seekers (ID and time only, INV-BC12-15). */
public interface PurgedSeekerRepository {

  boolean isPurged(JobSeekerId seeker);

  /** Inserts the tombstone; on conflict does nothing. */
  void markPurged(JobSeekerId seeker, Instant purgedAt);
}
