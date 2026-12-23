package org.jobsite.taxonomy.api.dto;

/** One change of a release. */
public record TaxonomyChangeResponse(String itemType, String code, String changeType) {}
