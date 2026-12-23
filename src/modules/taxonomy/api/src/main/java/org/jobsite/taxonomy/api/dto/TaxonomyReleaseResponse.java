package org.jobsite.taxonomy.api.dto;

import java.time.Instant;
import java.util.List;

/** A published release. */
public record TaxonomyReleaseResponse(
    long version, Instant publishedAt, List<TaxonomyChangeResponse> changes) {}
