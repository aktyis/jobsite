package org.jobsite.applicationtracking.acceptance.support;

import java.util.HashMap;
import java.util.Map;
import org.jobsite.applicationtracking.domain.model.SeekerProfileSnapshot;
import org.jobsite.applicationtracking.domain.port.SeekerProfileSnapshotPort;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/**
 * Port fake for BC-04: a profile is whatever the test put, a missing one is {@code
 * _PROFILE_NOT_FOUND}, an outage {@code _UPSTREAM_UNAVAILABLE}. The test may replace a profile
 * after the submission (A07).
 */
public final class FakeSeekerProfileSnapshotPort implements SeekerProfileSnapshotPort {

  private final Map<JobSeekerId, SeekerProfileSnapshot> profiles = new HashMap<>();
  private boolean down;
  private int calls;

  public void put(JobSeekerId seeker, SeekerProfileSnapshot profile) {
    profiles.put(seeker, profile);
  }

  public void outage(boolean value) {
    down = value;
  }

  public int calls() {
    return calls;
  }

  @Override
  public Result<SeekerProfileSnapshot> snapshot(JobSeekerId id) {
    calls++;
    if (down) {
      return Result.failure(
          Error.unavailable(Codes.UPSTREAM_UNAVAILABLE, "job seeker profile module unavailable"));
    }
    SeekerProfileSnapshot profile = profiles.get(id);
    return profile == null
        ? Result.failure(Error.invalidState(Codes.PROFILE_NOT_FOUND, "no confirmed profile"))
        : Result.success(profile);
  }
}
