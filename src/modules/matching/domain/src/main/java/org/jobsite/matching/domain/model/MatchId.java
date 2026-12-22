package org.jobsite.matching.domain.model;

import java.util.Objects;
import org.jobsite.buildingblocks.domain.Identifier;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/** A match is identified by the (seeker, job) pair, so recalculation is idempotent. */
public record MatchId(JobSeekerId jobSeekerId, JobPostingId jobPostingId) implements Identifier {

  public MatchId {
    Objects.requireNonNull(jobSeekerId, "jobSeekerId");
    Objects.requireNonNull(jobPostingId, "jobPostingId");
  }

  /** {@code "<seekerUuid>:<jobUuid>"}, the aggregate id of #14. */
  public String asKey() {
    return jobSeekerId.value() + ":" + jobPostingId.value();
  }
}
