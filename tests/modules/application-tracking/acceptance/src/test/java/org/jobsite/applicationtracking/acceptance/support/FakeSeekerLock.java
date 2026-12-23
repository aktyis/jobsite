package org.jobsite.applicationtracking.acceptance.support;

import java.util.ArrayList;
import java.util.List;
import org.jobsite.applicationtracking.domain.port.SeekerLock;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/** Port fake: records the seekers locked; the lock itself is a no-op in memory. */
public final class FakeSeekerLock implements SeekerLock {

  private final List<JobSeekerId> locked = new ArrayList<>();

  @Override
  public void lock(JobSeekerId seeker) {
    locked.add(seeker);
  }

  public long lockCount(JobSeekerId seeker) {
    return locked.stream().filter(seeker::equals).count();
  }
}
