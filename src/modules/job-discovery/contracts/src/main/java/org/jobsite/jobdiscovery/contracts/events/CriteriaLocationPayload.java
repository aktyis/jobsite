package org.jobsite.jobdiscovery.contracts.events;

/**
 * A location filter inside {@link SearchCriteriaPayload} (#29). A flat payload record, so a
 * consumer's deserialisation runs no kernel {@code Location} rules (contracts review CX-08).
 *
 * @param governorate governorate code
 * @param locality locality code, or {@code null}
 */
public record CriteriaLocationPayload(String governorate, String locality) {}
