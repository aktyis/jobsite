package org.jobsite.applicationtracking.application.query;

import java.time.Instant;
import java.util.UUID;

/** A row of the employer's list: ids and status only, no personal data (G-XQ-33). */
public record EmployerApplicationView(
    UUID applicationId,
    UUID jobPostingId,
    String jobTitle,
    UUID jobSeekerId,
    Instant submittedAt,
    String status,
    Instant lastStatusChangeAt) {}
