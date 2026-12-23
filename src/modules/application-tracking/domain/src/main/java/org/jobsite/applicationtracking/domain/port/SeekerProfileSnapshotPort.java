package org.jobsite.applicationtracking.domain.port;

import org.jobsite.applicationtracking.domain.model.SeekerProfileSnapshot;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/** BC-04: the confirmed profile with the current CV reference. */
public interface SeekerProfileSnapshotPort {

  /** Failures {@code _PROFILE_NOT_FOUND} and {@code _UPSTREAM_UNAVAILABLE}. */
  Result<SeekerProfileSnapshot> snapshot(JobSeekerId id);
}
