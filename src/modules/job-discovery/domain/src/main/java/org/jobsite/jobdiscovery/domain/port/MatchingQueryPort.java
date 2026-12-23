package org.jobsite.jobdiscovery.domain.port;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.jobdiscovery.domain.model.RecommendedJob;

/** BC-11 match percentages and recommendations; the adapter enforces the 800 ms budget. */
public interface MatchingQueryPort {

  /** Percentages of the jobs that have one (at most 200 ids); failure on timeout or outage. */
  Result<Map<JobPostingId, Integer>> matchPercentages(
      JobSeekerId seeker, Collection<JobPostingId> jobs);

  Result<List<RecommendedJob>> recommendedJobs(JobSeekerId seeker, int limit);
}
