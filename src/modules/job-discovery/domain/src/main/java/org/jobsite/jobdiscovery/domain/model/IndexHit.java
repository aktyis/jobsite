package org.jobsite.jobdiscovery.domain.model;

/** One hit of an index search. */
public record IndexHit(JobListingDocument document, double score) {}
