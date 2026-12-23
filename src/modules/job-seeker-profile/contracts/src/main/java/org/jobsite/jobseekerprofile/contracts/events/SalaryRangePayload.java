package org.jobsite.jobseekerprofile.contracts.events;

import java.math.BigDecimal;

/**
 * Expected salary in {@link PreferencesPayload} (Event Map #6). Either bound may be {@code null}.
 *
 * @param min lower bound, may be {@code null}
 * @param max upper bound, may be {@code null}
 * @param currency ISO 4217 currency code
 */
public record SalaryRangePayload(BigDecimal min, BigDecimal max, String currency) {}
