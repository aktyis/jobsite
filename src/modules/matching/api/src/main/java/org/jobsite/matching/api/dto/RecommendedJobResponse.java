package org.jobsite.matching.api.dto;

import java.util.List;
import java.util.UUID;

/** A job recommended to the seeker. */
public record RecommendedJobResponse(
    UUID jobPostingId,
    int matchPercentage,
    String overallFit,
    String reasonType,
    List<String> topCriteria,
    List<InsightItemResponse> strengths,
    List<InsightItemResponse> gaps) {}
