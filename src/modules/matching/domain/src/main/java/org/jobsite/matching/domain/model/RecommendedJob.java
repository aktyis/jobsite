package org.jobsite.matching.domain.model;

import org.jobsite.buildingblocks.sharedkernel.JobPostingId;

/** A recommended job: the displayed percentage, the combined ordering score and the reason. */
public record RecommendedJob(
    JobPostingId id, int matchPercentage, int combinedScore, RecommendationReason reason) {}
