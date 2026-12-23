package org.jobsite.applicationtracking.api.dto;

import java.time.Instant;
import java.util.UUID;

/** A row of the seeker's dashboard. */
public record SeekerApplicationResponse(
    UUID applicationId,
    UUID jobPostingId,
    String jobTitle,
    String jobTitleLanguage,
    String employerName,
    Instant submittedAt,
    String status,
    Instant lastStatusChangeAt) {}
