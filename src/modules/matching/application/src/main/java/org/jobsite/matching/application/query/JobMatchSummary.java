package org.jobsite.matching.application.query;

import org.jobsite.buildingblocks.sharedkernel.JobPostingId;

/** One row of the employer dashboard. */
public record JobMatchSummary(
    JobPostingId id,
    int matchedCandidates,
    int shortlisted,
    boolean recommendable,
    boolean activeView) {}
