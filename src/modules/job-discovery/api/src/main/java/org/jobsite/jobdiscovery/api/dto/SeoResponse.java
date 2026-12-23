package org.jobsite.jobdiscovery.api.dto;

/** SEO data of a job page. */
public record SeoResponse(String title, String description, String canonicalPath) {}
