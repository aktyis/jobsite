package org.jobsite.jobdiscovery.domain.repository;

import java.time.Instant;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.jobdiscovery.domain.model.SavedSearchId;

/** The (saved search, job) pairs that already produced an alert (INV-BC12-10). */
public interface SavedSearchMatchRepository {

  /** True only when a row was added; false when the pair already existed. */
  boolean insertIfAbsent(
      SavedSearchId search, JobPostingId job, JobSeekerId seeker, Instant matchedAt);

  int deleteBySeeker(JobSeekerId seeker);
}
