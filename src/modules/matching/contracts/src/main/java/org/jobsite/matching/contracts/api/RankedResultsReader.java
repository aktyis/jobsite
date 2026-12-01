package org.jobsite.matching.contracts.api;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/**
 * Synchronous, used by BC-12 Job Discovery for logged-in seekers (FR-63, US-22, EM §6). Local reads
 * only. Budget: BC-12 calls with an 800 ms timeout and degrades to relevance order (G-XQ-31).
 */
public interface RankedResultsReader {

  /**
   * "Recommended for you": ranked, threshold-filtered, recommendable jobs.
   *
   * @param jobSeekerId the seeker
   * @param limit 1..50
   * @return empty for unknown, deactivated or deleted seekers
   */
  List<RecommendedJobView> recommendedJobs(JobSeekerId jobSeekerId, int limit);

  /**
   * Match percentage per job for a results page. Jobs without a non-withdrawn match are absent from
   * the map. Includes below-threshold scores (display only, G-XQ-31).
   *
   * @param jobSeekerId the seeker
   * @param jobPostingIds 1..200 ids
   * @return empty for deactivated or deleted seekers
   * @throws IllegalArgumentException for more than 200 ids (caller bug)
   */
  Map<JobPostingId, Integer> matchPercentages(
      JobSeekerId jobSeekerId, Collection<JobPostingId> jobPostingIds);
}
