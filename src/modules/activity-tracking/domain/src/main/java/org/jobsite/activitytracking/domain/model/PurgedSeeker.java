package org.jobsite.activitytracking.domain.model;

import java.time.Instant;
import java.util.Objects;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/** Tombstone of a seeker whose activity was purged (INV-BC10-10). */
public record PurgedSeeker(JobSeekerId jobSeekerId, Instant purgedAt) {

  public PurgedSeeker {
    Objects.requireNonNull(jobSeekerId, "jobSeekerId");
    Objects.requireNonNull(purgedAt, "purgedAt");
  }
}
