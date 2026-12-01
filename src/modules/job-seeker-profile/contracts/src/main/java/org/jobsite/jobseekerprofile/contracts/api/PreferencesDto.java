package org.jobsite.jobseekerprofile.contracts.api;

import java.math.BigDecimal;
import java.util.List;

/**
 * Job preferences (package §9.3).
 *
 * @param jobTypes preferred contract types
 * @param industryCodes preferred industries
 * @param locations preferred locations
 * @param salaryMin salary lower bound, may be {@code null}
 * @param salaryMax salary upper bound, may be {@code null}
 * @param currency ISO 4217 currency code
 * @param workArrangements preferred work arrangements
 */
public record PreferencesDto(
    List<String> jobTypes,
    List<String> industryCodes,
    List<LocationDto> locations,
    BigDecimal salaryMin,
    BigDecimal salaryMax,
    String currency,
    List<String> workArrangements) {}
