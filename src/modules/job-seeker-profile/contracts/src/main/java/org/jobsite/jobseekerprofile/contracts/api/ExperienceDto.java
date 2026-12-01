package org.jobsite.jobseekerprofile.contracts.api;

import java.time.YearMonth;
import java.util.UUID;

/**
 * An experience entry (package §9.3).
 *
 * @param entryId local entry ID
 * @param company company
 * @param occupationCode {@code OccupationCode} value, may be {@code null}
 * @param roleTitle role title
 * @param from first month
 * @param to last month, {@code null} while current
 */
public record ExperienceDto(
    UUID entryId,
    String company,
    String occupationCode,
    String roleTitle,
    YearMonth from,
    YearMonth to) {}
