package org.jobsite.jobseekerprofile.domain.model;

import java.time.LocalDate;

/** An education entry. */
public record EducationEntry(
    EducationEntryId id,
    String educationLevel,
    String fieldOfStudy,
    String institution,
    LocalDate startDate,
    LocalDate endDate) {}
