package org.jobsite.matching.domain.model;

import org.jobsite.buildingblocks.sharedkernel.JobPostingId;

/** A job that passed the seeker-side filters, with the score it was ranked by. */
public record RankedJob(
    JobPostingId id,
    int matchPercentage,
    int rankingKey,
    OverallFit fit,
    MatchScore score,
    FitInsight insight) {}
