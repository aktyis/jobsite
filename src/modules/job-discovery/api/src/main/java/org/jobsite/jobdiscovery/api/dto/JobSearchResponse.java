package org.jobsite.jobdiscovery.api.dto;

import java.util.List;
import java.util.Map;

/** Result page of GET /job-listings. */
public record JobSearchResponse(
    List<JobCardResponse> items,
    long total,
    int page,
    int size,
    List<JobCardResponse> recommendedForYou,
    List<SuggestionResponse> suggestions,
    Map<String, Object> activeFilters,
    boolean matchDegraded,
    boolean expansionDegraded) {}
