package org.jobsite.applicationtracking.domain.port;

import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/** Transaction-scoped lock per seeker: a purge never interleaves with a late seeker event. */
public interface SeekerLock {

  void lock(JobSeekerId seeker);
}
