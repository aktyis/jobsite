package org.jobsite.matching.contracts.api;

import java.util.List;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;

/**
 * One recommended job of {@link RankedResultsReader#recommendedJobs}.
 *
 * @param jobPostingId the posting
 * @param matchPercentage overall score 0..100
 * @param overallFit STRONG, GOOD or PARTIAL
 * @param reasonType CONTENT_BASED or COLLABORATIVE
 * @param topCriteria the best-scoring criterion names
 */
public record RecommendedJobView(
    JobPostingId jobPostingId,
    int matchPercentage,
    String overallFit,
    String reasonType,
    List<String> topCriteria) {}
