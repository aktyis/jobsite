package org.jobsite.matching.api.dto;

import java.util.UUID;

/** Matching figures of one job for the employer dashboard. */
public record JobMatchSummaryResponse(
    UUID jobPostingId,
    int matchedCandidates,
    int shortlisted,
    boolean recommendable,
    boolean activeView) {}
