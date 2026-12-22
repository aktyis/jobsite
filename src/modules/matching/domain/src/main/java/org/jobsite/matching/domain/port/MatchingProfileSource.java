package org.jobsite.matching.domain.port;

import java.util.Optional;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/**
 * Port onto BC-09. An empty Optional means "profile not built (or seeker purged)"; a failure is
 * {@code MATCHING_UPSTREAM_UNAVAILABLE} (UNAVAILABLE). Never called while scoring (INV-BC11-29).
 */
public interface MatchingProfileSource {

  Result<Optional<SeekerProfileSnapshot>> seekerProfile(JobSeekerId id);

  Result<Optional<JobProfileSnapshot>> jobProfile(JobPostingId id);
}
