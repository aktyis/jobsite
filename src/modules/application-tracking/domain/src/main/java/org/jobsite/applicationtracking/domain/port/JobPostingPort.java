package org.jobsite.applicationtracking.domain.port;

import org.jobsite.applicationtracking.domain.model.JobSnapshot;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;

/** BC-07: the job as ApplyToJob needs it; outages are {@code _UPSTREAM_UNAVAILABLE}. */
public interface JobPostingPort {

  /** Failure {@code _JOB_NOT_FOUND} for an unknown job. */
  Result<JobSnapshot> findJob(JobPostingId id);
}
