package org.jobsite.jobseekerprofile.contracts.api;

import java.time.LocalDate;
import java.util.UUID;

/**
 * An education entry (package §9.3).
 *
 * @param entryId local entry ID
 * @param educationLevel {@code EDUCATION_LEVEL} reference code
 * @param fieldOfStudy field of study
 * @param institution institution
 * @param startDate start date, may be {@code null}
 * @param endDate end date, may be {@code null}
 */
public record EducationDto(
    UUID entryId,
    String educationLevel,
    String fieldOfStudy,
    String institution,
    LocalDate startDate,
    LocalDate endDate) {}
