package org.jobsite.jobdiscovery.domain.repository;

import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.jobdiscovery.domain.model.SeekerAlertState;

/** Alert state per seeker. */
public interface SeekerAlertStateRepository {

  Optional<SeekerAlertState> findById(JobSeekerId seeker);

  /** False for an unknown seeker. */
  boolean isSuspended(JobSeekerId seeker);

  void save(SeekerAlertState state);

  int deleteBySeeker(JobSeekerId seeker);
}
