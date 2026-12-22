package org.jobsite.jobposting.domain.model;

/**
 * Result of a partner re-import on the aggregate: the decision taken and whether anything changed.
 */
public record PartnerUpdateOutcome(ReimportDecision decision, boolean changed) {}
