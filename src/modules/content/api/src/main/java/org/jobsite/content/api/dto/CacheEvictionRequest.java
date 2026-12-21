package org.jobsite.content.api.dto;

/**
 * CMS webhook body (informational).
 *
 * @param model CMS content type
 * @param ref changed entry
 */
public record CacheEvictionRequest(String model, String ref) {}
