package org.jobsite.jobdiscovery.application.testkit;

import java.util.ArrayList;
import java.util.List;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.jobdiscovery.domain.port.SeekerLock;

/** Counts the advisory locks taken (the real lock is a database call). */
public final class FakeSeekerLock implements SeekerLock {

  private final List<JobSeekerId> locked = new ArrayList<>();

  @Override
  public void lock(JobSeekerId seeker) {
    locked.add(seeker);
  }

  public List<JobSeekerId> locked() {
    return List.copyOf(locked);
  }

  public long timesLocked(JobSeekerId seeker) {
    return locked.stream().filter(seeker::equals).count();
  }
}
