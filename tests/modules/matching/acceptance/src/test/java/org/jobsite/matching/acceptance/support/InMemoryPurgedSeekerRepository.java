package org.jobsite.matching.acceptance.support;

import java.time.Instant;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.matching.domain.repository.PurgedSeekerRepository;

/** In-memory tombstones (SAGA-AD-6): {@code markPurged} is "on conflict do nothing". */
public final class InMemoryPurgedSeekerRepository extends MapStore<JobSeekerId, Instant>
    implements PurgedSeekerRepository {

  @Override
  public boolean isPurged(JobSeekerId seeker) {
    return rows.containsKey(seeker);
  }

  @Override
  public void markPurged(JobSeekerId seeker, Instant purgedAt) {
    rows.putIfAbsent(seeker, purgedAt);
  }

  public Instant purgedAt(JobSeekerId seeker) {
    return rows.get(seeker);
  }
}
