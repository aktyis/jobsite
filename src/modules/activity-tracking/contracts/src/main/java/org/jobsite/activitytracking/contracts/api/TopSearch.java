package org.jobsite.activitytracking.contracts.api;

/**
 * One entry of {@link ActivityReportReader#topSearches}.
 *
 * @param normalizedQuery normalised keywords, at most 100 characters (G-XQ-16)
 * @param count number of searches
 */
public record TopSearch(String normalizedQuery, long count) {}
