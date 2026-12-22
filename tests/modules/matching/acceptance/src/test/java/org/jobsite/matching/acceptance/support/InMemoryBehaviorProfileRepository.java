package org.jobsite.matching.acceptance.support;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.matching.domain.model.BehaviorProfile;
import org.jobsite.matching.domain.repository.BehaviorProfileRepository;

/**
 * Behavior profiles by seeker. {@code findNeighbours}: other seekers with a signal on any given
 * job.
 */
public final class InMemoryBehaviorProfileRepository extends MapStore<JobSeekerId, BehaviorProfile>
    implements BehaviorProfileRepository {

  public boolean has(JobSeekerId seeker) {
    BehaviorProfile p = rows.get(seeker);
    return p != null && !p.signals().isEmpty();
  }

  @Override
  public Optional<BehaviorProfile> findBySeeker(JobSeekerId seeker) {
    return Optional.ofNullable(rows.get(seeker));
  }

  @Override
  public void save(BehaviorProfile profile) {
    rows.put(profile.jobSeekerId(), profile);
    countSave();
  }

  @Override
  public List<BehaviorProfile> findNeighbours(JobSeekerId self, Set<JobPostingId> engagedJobs) {
    return rows.values().stream()
        .filter(p -> !p.jobSeekerId().equals(self))
        .filter(p -> p.signals().keySet().stream().anyMatch(engagedJobs::contains))
        .toList();
  }

  @Override
  public int deleteBySeeker(JobSeekerId seeker) {
    return rows.remove(seeker) == null ? 0 : 1;
  }
}
