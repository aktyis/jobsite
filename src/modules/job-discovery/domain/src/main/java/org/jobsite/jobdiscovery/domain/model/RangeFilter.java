package org.jobsite.jobdiscovery.domain.model;

/**
 * Inclusive range; {@code null} bound = open; bounds are BigDecimal, Integer, LocalDate, Instant.
 */
public record RangeFilter(String field, Object gte, Object lte) implements IndexFilter {}
