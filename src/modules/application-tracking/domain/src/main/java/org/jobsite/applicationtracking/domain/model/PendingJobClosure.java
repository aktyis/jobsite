package org.jobsite.applicationtracking.domain.model;

import java.time.Instant;
import java.util.Objects;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;

/** Work item: the open applications of this job must be closed (not an aggregate). */
public record PendingJobClosure(
    JobPostingId jobPostingId, ClosureReason reason, Instant requestedAt) {

  public PendingJobClosure {
    Objects.requireNonNull(jobPostingId, "jobPostingId");
    Objects.requireNonNull(reason, "reason");
    Objects.requireNonNull(requestedAt, "requestedAt");
  }
}
