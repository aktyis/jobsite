package org.jobsite.matching.domain.repository;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.matching.domain.model.BehaviorProfile;

/** Behavior signals per seeker (only consenting seekers). */
public interface BehaviorProfileRepository {

  Optional<BehaviorProfile> findBySeeker(JobSeekerId seeker);

  void save(BehaviorProfile profile);

  /** Other seekers with a signal on any of {@code engagedJobs}. */
  List<BehaviorProfile> findNeighbours(JobSeekerId self, Set<JobPostingId> engagedJobs);

  int deleteBySeeker(JobSeekerId seeker);
}
