package org.jobsite.jobdiscovery.application.testkit;

import java.time.Instant;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.jobdiscovery.domain.repository.PurgedSeekerRepository;

/** In-memory tombstones (SAGA-AD-7): {@code markPurged} is "on conflict do nothing". */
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

  public int size() {
    return rows.size();
  }
}
