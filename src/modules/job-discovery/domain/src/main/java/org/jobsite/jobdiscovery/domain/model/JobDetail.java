package org.jobsite.jobdiscovery.domain.model;

import java.util.List;

/** A job detail page (package 10). */
public record JobDetail(
    JobListingCard card,
    String summary,
    List<String> skillCodes,
    String educationLevel,
    Integer experienceMin,
    Integer experienceMax,
    String occupationCode,
    String sectorCode,
    SeoData seo,
    String schemaOrgJsonLd,
    Integer matchPercentage) {}
