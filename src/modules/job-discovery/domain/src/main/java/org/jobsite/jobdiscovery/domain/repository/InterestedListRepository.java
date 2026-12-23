package org.jobsite.jobdiscovery.domain.repository;

import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.jobdiscovery.domain.model.InterestedList;

/** Interested Lists; the stored version is the optimistic lock. */
public interface InterestedListRepository {

  /** Empty when the seeker never saved a job. */
  Optional<InterestedList> findById(JobSeekerId seeker);

  void save(InterestedList list);

  /** Deletes the list and its jobs; returns how many lists were deleted. */
  int deleteBySeeker(JobSeekerId seeker);
}
