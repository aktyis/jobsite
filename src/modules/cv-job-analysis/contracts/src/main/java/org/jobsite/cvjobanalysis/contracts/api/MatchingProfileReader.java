package org.jobsite.cvjobanalysis.contracts.api;

import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/**
 * Read-through API for BC-11 Matching subscribers on #12 / #13 to refresh their local projections
 * (G-XQ-06, EM §6). Never in the scoring loop. Single-key reads (SHOULD be at most 50 ms p95).
 */
public interface MatchingProfileReader {

  /** The latest seeker matching profile; empty if none was built (or the seeker was purged). */
  Optional<SeekerMatchingProfileView> findSeekerMatchingProfile(JobSeekerId jobSeekerId);

  /** The latest job requirement profile; empty if the posting was never analysed. */
  Optional<JobRequirementProfileView> findJobRequirementProfile(JobPostingId jobPostingId);
}
