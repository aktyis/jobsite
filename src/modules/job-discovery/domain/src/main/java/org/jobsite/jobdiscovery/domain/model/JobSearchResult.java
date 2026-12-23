package org.jobsite.jobdiscovery.domain.model;

import java.util.List;

/** Result of a search (package 10). */
public record JobSearchResult(
    List<JobListingCard> items,
    long total,
    List<JobListingCard> recommendedForYou,
    List<SearchSuggestion> suggestions,
    boolean matchDegraded,
    boolean expansionDegraded) {}
