package org.jobsite.matching.domain.repository;

import java.time.Instant;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/** Tombstones of purged seekers (ID only), the purge guard of INV-BC11-36. */
public interface PurgedSeekerRepository {

  boolean isPurged(JobSeekerId seeker);

  /** Idempotent. */
  void markPurged(JobSeekerId seeker, Instant purgedAt);
}
