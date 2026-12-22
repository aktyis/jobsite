package org.jobsite.partnerintegration.domain.model;

/** One issue of a non-compliant job (BC-07 verdict as BC-08 sees it). */
public record ComplianceIssue(String field, String rule, String message) {}
