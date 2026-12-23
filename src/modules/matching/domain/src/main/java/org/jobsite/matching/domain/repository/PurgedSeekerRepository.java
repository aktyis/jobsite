package org.jobsite.matching.domain.repository;

import java.time.Instant;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/** Tombstones of purged seekers (ID only), the purge guard of INV-BC11-36. */
public interface PurgedSeekerRepository {

  boolean isPurged(JobSeekerId seeker);

  /** The tombstoned seekers among {@code seekers}. */
  default java.util.Set<JobSeekerId> purgedAmong(java.util.Collection<JobSeekerId> seekers) {
    return seekers.stream().filter(this::isPurged).collect(java.util.stream.Collectors.toSet());
  }

  /** Idempotent. */
  void markPurged(JobSeekerId seeker, Instant purgedAt);
}
