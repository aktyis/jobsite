package org.jobsite.matching.acceptance.support;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.matching.domain.model.JobRequirementProfile;
import org.jobsite.matching.domain.model.SeekerMatchingProfile;
import org.jobsite.matching.domain.port.JobProfileSnapshot;
import org.jobsite.matching.domain.port.MatchingProfileSource;
import org.jobsite.matching.domain.port.SeekerProfileSnapshot;

/**
 * Port fake for BC-09 (slice plan rule 18): what BC-09 would answer right now. Unknown ids give an
 * empty Optional (profile not built / seeker purged); {@link #unavailable} makes every call fail
 * with {@code MATCHING_UPSTREAM_UNAVAILABLE} (kind UNAVAILABLE).
 */
public final class FakeMatchingProfileSource implements MatchingProfileSource {

  private final Map<JobSeekerId, SeekerProfileSnapshot> seekers = new HashMap<>();
  private final Map<JobPostingId, JobProfileSnapshot> jobs = new HashMap<>();
  private boolean unavailable;

  public void putSeeker(JobSeekerId id, SeekerMatchingProfile profile, int version) {
    seekers.put(id, new SeekerProfileSnapshot(profile, version));
  }

  public void putJob(
      JobPostingId id, EmployerId employer, JobRequirementProfile profile, int version) {
    jobs.put(id, new JobProfileSnapshot(profile, version, employer));
  }

  public void unavailable(boolean value) {
    this.unavailable = value;
  }

  private static <T> Result<Optional<T>> down() {
    return Result.failure(
        Error.unavailable("MATCHING_UPSTREAM_UNAVAILABLE", "BC-09 is not available (test)"));
  }

  @Override
  public Result<Optional<SeekerProfileSnapshot>> seekerProfile(JobSeekerId id) {
    return unavailable ? down() : Result.success(Optional.ofNullable(seekers.get(id)));
  }

  @Override
  public Result<Optional<JobProfileSnapshot>> jobProfile(JobPostingId id) {
    return unavailable ? down() : Result.success(Optional.ofNullable(jobs.get(id)));
  }
}
