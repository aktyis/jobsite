package org.jobsite.jobseekerprofile.contracts.events;

import java.util.List;

/**
 * Job preferences carried by {@link JobPreferencesChanged} (Event Map #6).
 *
 * @param jobTypes preferred contract types ({@code ContractType} names)
 * @param industryCodes preferred industries (Taxonomy {@code INDUSTRY} codes)
 * @param locations preferred locations
 * @param salaryRange expected salary range, may be {@code null}
 * @param workArrangements preferred work arrangements ({@code WorkArrangement} names)
 */
public record PreferencesPayload(
    List<String> jobTypes,
    List<String> industryCodes,
    List<LocationPayload> locations,
    SalaryRangePayload salaryRange,
    List<String> workArrangements) {}
