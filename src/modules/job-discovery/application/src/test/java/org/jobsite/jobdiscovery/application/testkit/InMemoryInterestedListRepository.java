package org.jobsite.jobdiscovery.application.testkit;

import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.jobdiscovery.domain.model.InterestedList;
import org.jobsite.jobdiscovery.domain.repository.InterestedListRepository;

/** In-memory interested lists keyed by seeker. */
public final class InMemoryInterestedListRepository extends MapStore<JobSeekerId, InterestedList>
    implements InterestedListRepository {

  @Override
  public Optional<InterestedList> findById(JobSeekerId seeker) {
    return Optional.ofNullable(rows.get(seeker));
  }

  @Override
  public void save(InterestedList list) {
    countSave();
    rows.put(list.jobSeekerId(), list);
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
