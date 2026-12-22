package org.jobsite.jobposting.domain.policy;

/** One failed rule; {@code field} is the {@code CanonicalJobPosting} component name. */
public record ComplianceViolation(String field, String rule, String message) {}
