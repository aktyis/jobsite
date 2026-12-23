package org.jobsite.matching.domain.model;

import java.time.Instant;
import java.util.Objects;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;

/** Local projection of a job (package 5.0). Immutable: every change returns a copy. */
public record JobMatchingView(
    JobPostingId jobPostingId,
    EmployerId employerId,
    JobRequirementProfile profile,
    int profileVersion,
    boolean statusRecommendable,
    boolean employerActive,
    boolean archived,
    Instant updatedAt) {

  public JobMatchingView {
    Objects.requireNonNull(jobPostingId, "jobPostingId");
    Objects.requireNonNull(updatedAt, "updatedAt");
  }

  /** A job seen for the first time through #13 only: not yet published. */
  public static JobMatchingView unpublished(JobPostingId id, Instant now) {
    return new JobMatchingView(id, null, null, 0, false, true, false, now);
  }

  /** Published, employer active, not archived and a profile is known (package 5.0). */
  public boolean recommendable() {
    return statusRecommendable && employerActive && profile != null;
  }

  /** #22: recommendable again, employer active, not archived. */
  public JobMatchingView published(EmployerId employer, Instant now) {
    return new JobMatchingView(
        jobPostingId,
        employer != null ? employer : employerId,
        profile,
        profileVersion,
        true,
        true,
        false,
        now);
  }

  public JobMatchingView withProfile(
      JobRequirementProfile p, int version, EmployerId employer, Instant now) {
    return new JobMatchingView(
        jobPostingId,
        employer != null ? employer : employerId,
        p,
        version,
        statusRecommendable,
        employerActive,
        archived,
        now);
  }

  public JobMatchingView notRecommendable(boolean archive, Instant now) {
    return new JobMatchingView(
        jobPostingId,
        employerId,
        profile,
        profileVersion,
        false,
        employerActive,
        archived || archive,
        now);
  }

  public JobMatchingView withEmployerActive(boolean active) {
    return new JobMatchingView(
        jobPostingId,
        employerId,
        profile,
        profileVersion,
        statusRecommendable,
        active,
        archived,
        updatedAt);
  }
}
