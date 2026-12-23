package org.jobsite.jobdiscovery.application.testkit;

import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.jobdiscovery.domain.model.SeekerAlertState;
import org.jobsite.jobdiscovery.domain.repository.SeekerAlertStateRepository;

/** In-memory alert states keyed by seeker. */
public final class InMemorySeekerAlertStateRepository
    extends MapStore<JobSeekerId, SeekerAlertState> implements SeekerAlertStateRepository {

  @Override
  public Optional<SeekerAlertState> findById(JobSeekerId seeker) {
    return Optional.ofNullable(rows.get(seeker));
  }

  @Override
  public boolean isSuspended(JobSeekerId seeker) {
    SeekerAlertState s = rows.get(seeker);
    return s != null && s.suspended();
  }

  @Override
  public void save(SeekerAlertState state) {
    countSave();
    rows.put(state.jobSeekerId(), state);
  }

  @Override
  public int deleteBySeeker(JobSeekerId seeker) {
    return rows.remove(seeker) == null ? 0 : 1;
  }

  public int size() {
    return rows.size();
  }

  public boolean has(JobSeekerId seeker) {
    return rows.containsKey(seeker);
  }
}
