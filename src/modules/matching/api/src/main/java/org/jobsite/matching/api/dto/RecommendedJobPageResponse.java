package org.jobsite.matching.api.dto;

import java.util.List;

/** A page of recommended jobs. */
public record RecommendedJobPageResponse(
    List<RecommendedJobResponse> items, int page, int size, long totalItems) {}
