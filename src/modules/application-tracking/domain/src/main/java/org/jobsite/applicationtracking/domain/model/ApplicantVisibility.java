package org.jobsite.applicationtracking.domain.model;

import java.time.Instant;
import java.util.Objects;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/** One row per seeker: hidden while the seeker is deactivated (INV-BC13-16). */
public record ApplicantVisibility(JobSeekerId jobSeekerId, boolean hidden, Instant changedAt) {

  public ApplicantVisibility {
    Objects.requireNonNull(jobSeekerId, "jobSeekerId");
    Objects.requireNonNull(changedAt, "changedAt");
  }

  /** State-based guard: an event is applied only when it is strictly newer than this row. */
  public boolean accepts(Instant eventAt) {
    return eventAt.isAfter(changedAt);
  }
}
