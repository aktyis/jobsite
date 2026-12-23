package org.jobsite.jobdiscovery.domain.model;

import org.jobsite.buildingblocks.sharedkernel.JobPostingId;

/** A threshold-filtered recommendation of BC-11. */
public record RecommendedJob(JobPostingId jobPostingId, int matchPercentage) {}
