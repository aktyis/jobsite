package org.jobsite.applicationtracking.domain.repository;

import java.time.Instant;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/** Tombstones of purged seekers (ID and time only, INV-BC13-17). */
public interface PurgedSeekerRepository {

  boolean isPurged(JobSeekerId seeker);

  /** Idempotent: a second call keeps the first tombstone. */
  void markPurged(JobSeekerId seeker, Instant purgedAt);
}
