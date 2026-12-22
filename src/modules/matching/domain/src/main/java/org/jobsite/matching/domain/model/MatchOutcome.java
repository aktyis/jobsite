package org.jobsite.matching.domain.model;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/** What became of a match: applied and hired timestamps and the score at hire. Immutable. */
public record MatchOutcome(
    JobSeekerId jobSeekerId,
    JobPostingId jobPostingId,
    UUID applicationId,
    Instant appliedAt,
    Instant hiredAt,
    Integer scoreAtHire,
    Integer policyVersionAtHire) {

  public MatchOutcome {
    Objects.requireNonNull(jobSeekerId, "jobSeekerId");
    Objects.requireNonNull(jobPostingId, "jobPostingId");
    Objects.requireNonNull(applicationId, "applicationId");
  }

  public static MatchOutcome applied(
      JobSeekerId seeker, JobPostingId job, UUID applicationId, Instant appliedAt) {
    return new MatchOutcome(seeker, job, applicationId, appliedAt, null, null, null);
  }

  public MatchOutcome withApplied(UUID application, Instant at) {
    return new MatchOutcome(
        jobSeekerId, jobPostingId, application, at, hiredAt, scoreAtHire, policyVersionAtHire);
  }

  public MatchOutcome withHire(UUID application, Instant at, Integer score, Integer policyVersion) {
    return new MatchOutcome(
        jobSeekerId, jobPostingId, application, appliedAt, at, score, policyVersion);
  }
}
