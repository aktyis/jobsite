package org.jobsite.activitytracking.acceptance.support;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import org.jobsite.activitytracking.domain.model.PurgedSeeker;
import org.jobsite.activitytracking.domain.repository.PurgedSeekerRepository;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/** In-memory {@link PurgedSeekerRepository}: the tombstones, upsert semantics (idempotent). */
public final class InMemoryPurgedSeekerRepository implements PurgedSeekerRepository {

  private final Map<JobSeekerId, PurgedSeeker> rows = new HashMap<>();

  @Override
  public synchronized boolean exists(JobSeekerId id) {
    return rows.containsKey(id);
  }

  @Override
  public synchronized void upsert(PurgedSeeker seeker) {
    rows.put(seeker.jobSeekerId(), seeker);
  }

  public synchronized Optional<PurgedSeeker> find(JobSeekerId id) {
    return Optional.ofNullable(rows.get(id));
  }

  public synchronized int size() {
    return rows.size();
  }
}
