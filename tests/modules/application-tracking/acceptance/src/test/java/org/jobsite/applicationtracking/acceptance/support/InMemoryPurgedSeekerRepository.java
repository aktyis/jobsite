package org.jobsite.applicationtracking.acceptance.support;

import java.time.Instant;
import org.jobsite.applicationtracking.domain.repository.PurgedSeekerRepository;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/** In-memory tombstones (SAGA-AD-8): {@code markPurged} is "on conflict do nothing". */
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

  public int size() {
    return rows.size();
  }
}
