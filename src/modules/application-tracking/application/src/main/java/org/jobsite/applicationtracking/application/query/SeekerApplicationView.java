package org.jobsite.applicationtracking.application.query;

import java.time.Instant;
import java.util.UUID;

/** A row of the seeker's dashboard (US-83). */
public record SeekerApplicationView(
    UUID applicationId,
    UUID jobPostingId,
    String jobTitle,
    String jobTitleLanguage,
    String employerName,
    Instant submittedAt,
    String status,
    Instant lastStatusChangeAt) {}
