package org.jobsite.jobseekerprofile.application.command;

import java.util.UUID;

/** A suggestion the seeker corrected to {@code correctedValue}. */
public record CorrectedField(UUID fieldId, String correctedValue) {}
