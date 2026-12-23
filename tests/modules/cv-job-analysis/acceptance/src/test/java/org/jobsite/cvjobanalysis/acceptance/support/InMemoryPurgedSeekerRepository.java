package org.jobsite.cvjobanalysis.acceptance.support;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.cvjobanalysis.domain.repository.PurgedSeekerRepository;

/** In-memory tombstones (SAGA-AD-5): {@code markPurged} is "on conflict do nothing". */
public final class InMemoryPurgedSeekerRepository implements PurgedSeekerRepository, Snapshottable {

  private Map<JobSeekerId, Instant> rows = new HashMap<>();

  @Override
  public boolean isPurged(JobSeekerId id) {
    return rows.containsKey(id);
  }

  @Override
  public void markPurged(JobSeekerId id, Instant purgedAt) {
    rows.putIfAbsent(id, purgedAt);
  }

  public Instant purgedAt(JobSeekerId id) {
    return rows.get(id);
  }

  @Override
  public Object snapshot() {
    return new HashMap<>(rows);
  }

  @Override
  @SuppressWarnings("unchecked") // the snapshot is the map made by snapshot()
  public void restore(Object snapshot) {
    rows = new HashMap<>((Map<JobSeekerId, Instant>) snapshot);
  }
}
