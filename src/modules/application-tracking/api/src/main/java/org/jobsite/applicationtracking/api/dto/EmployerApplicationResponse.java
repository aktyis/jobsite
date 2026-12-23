package org.jobsite.applicationtracking.api.dto;

import java.time.Instant;
import java.util.UUID;

/** A row of the employer's list: no personal data (G-XQ-33). */
public record EmployerApplicationResponse(
    UUID applicationId,
    UUID jobPostingId,
    String jobTitle,
    UUID jobSeekerId,
    Instant submittedAt,
    String status,
    Instant lastStatusChangeAt) {}
