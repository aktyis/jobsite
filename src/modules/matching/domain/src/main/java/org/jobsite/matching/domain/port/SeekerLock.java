package org.jobsite.matching.domain.port;

import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/**
 * Transaction-scoped lock per seeker, namespaced {@code matching:}; taken before the tombstone
 * check so a late event cannot slip past a running purge.
 */
public interface SeekerLock {

  void lock(JobSeekerId seeker);
}
