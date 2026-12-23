package org.jobsite.jobdiscovery.domain.model;

import java.time.Instant;
import java.util.Objects;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;

/** One saved job. */
public record SavedJob(JobPostingId jobPostingId, Instant savedAt) {

  public SavedJob {
    Objects.requireNonNull(jobPostingId, "jobPostingId");
    Objects.requireNonNull(savedAt, "savedAt");
  }
}
