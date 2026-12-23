package org.jobsite.jobdiscovery.domain.port;

import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/**
 * Transaction-scoped lock per seeker, taken before the tombstone check (rule 8, P3-BC04-T-ACKRACE).
 */
public interface SeekerLock {

  void lock(JobSeekerId seeker);
}
