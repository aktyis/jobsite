package org.jobsite.jobposting.contracts.api;

/**
 * One compliance violation (package §9.3).
 *
 * @param field {@code CanonicalJobPosting} component name
 * @param rule violated rule
 * @param message human-readable message
 */
public record ComplianceViolationView(String field, String rule, String message) {}
