package org.jobsite.activitytracking.domain.model;

import java.util.Objects;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/** A behavior signal an activity may give rise to, before the consent check. */
public record SignalCandidate(JobSeekerId seeker, SignalType type, JobPostingId jobPostingId) {

  public SignalCandidate {
    Objects.requireNonNull(seeker, "seeker");
    Objects.requireNonNull(type, "type");
  }
}
