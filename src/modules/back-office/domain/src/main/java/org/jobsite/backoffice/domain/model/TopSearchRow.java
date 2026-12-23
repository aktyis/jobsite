package org.jobsite.backoffice.domain.model;

/** A normalised search text and its count. */
public record TopSearchRow(String query, long count) {}
