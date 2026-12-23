package org.jobsite.activitytracking.domain.model;

/** A normalised search keyword with the number of searches (read side of the top searches). */
public record SearchCount(String normalizedQuery, long count) {}
