package org.jobsite.jobseekerprofile.contracts.api;

import java.time.LocalDate;
import java.util.UUID;

/**
 * A training entry (package §9.3).
 *
 * @param entryId local entry ID
 * @param trainingProgramCode {@code TrainingProgramCode} value, may be {@code null}
 * @param title title
 * @param issuer issuer
 * @param date completion date, may be {@code null}
 */
public record TrainingDto(
    UUID entryId, String trainingProgramCode, String title, String issuer, LocalDate date) {}
