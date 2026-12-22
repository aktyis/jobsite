package org.jobsite.activitytracking.api.dto;

/** A normalised search keyword and how often it was searched. */
public record TopSearchResponse(String normalizedQuery, long count) {}
