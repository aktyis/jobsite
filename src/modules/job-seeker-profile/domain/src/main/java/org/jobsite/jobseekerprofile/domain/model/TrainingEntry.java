package org.jobsite.jobseekerprofile.domain.model;

import java.time.LocalDate;
import org.jobsite.buildingblocks.sharedkernel.TrainingProgramCode;

/** A training entry. */
public record TrainingEntry(
    TrainingEntryId id, TrainingProgramCode program, String title, String issuer, LocalDate date) {}
