package org.jobsite.matching.acceptance.support;

import java.util.ArrayList;
import java.util.List;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.matching.application.command.BehaviorSignalInboxPurger;

/**
 * Fake of the allow-listed inbox purger (slice plan rule 11): records every call, deletes nothing.
 */
public final class FakeBehaviorSignalInboxPurger
    implements BehaviorSignalInboxPurger, Snapshottable {

  private List<JobSeekerId> calls = new ArrayList<>();

  public List<JobSeekerId> calls() {
    return List.copyOf(calls);
  }

  @Override
  public int deleteSeekerPayloadsOf(JobSeekerId seeker) {
    calls.add(seeker);
    return 0;
  }

  @Override
  public Object snapshot() {
    return new ArrayList<>(calls);
  }

  @Override
  @SuppressWarnings("unchecked") // made by snapshot()
  public void restore(Object snapshot) {
    calls = new ArrayList<>((List<JobSeekerId>) snapshot);
  }
}
