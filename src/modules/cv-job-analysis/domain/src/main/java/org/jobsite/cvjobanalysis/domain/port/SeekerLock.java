package org.jobsite.cvjobanalysis.domain.port;

import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/** Serialises everything done for one seeker until the end of the transaction. */
public interface SeekerLock {
  void lock(JobSeekerId seeker);
}
