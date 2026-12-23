package org.jobsite.jobdiscovery.domain.model;

/**
 * What the domain asks the listing index for: a query, a sort ({@code null} = relevance), a page.
 */
public record IndexSearchSpec(IndexQuerySpec query, IndexSort sort, int from, int size) {}
